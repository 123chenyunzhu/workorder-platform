package com.workorder.ticket;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.workorder.auth.AuthUser;
import com.workorder.auth.Role;
import com.workorder.auth.UserService;
import com.workorder.common.BusinessException;
import com.workorder.common.ErrorCode;
import com.workorder.common.PageResult;
import com.workorder.customer.Customer;
import com.workorder.customer.CustomerService;
import com.workorder.ticket.dto.ActivityView;
import com.workorder.ticket.dto.AssignRequest;
import com.workorder.ticket.dto.CreateTicketRequest;
import com.workorder.ticket.dto.TicketDetail;
import com.workorder.ticket.dto.TicketSummary;
import com.workorder.ticket.dto.TransitionRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 工单上下文的唯一入口。状态机、权限守卫、乐观锁、时间线都关在这里，
 * controller 与导出都只跟这个接口打交道。
 */
@Service
public class TicketService {

    private static final DateTimeFormatter TICKET_NO_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");

    private final TicketMapper ticketMapper;
    private final TicketActivityMapper activityMapper;
    private final CustomerService customerService;
    private final UserService userService;
    private final Clock clock;

    public TicketService(TicketMapper ticketMapper,
                         TicketActivityMapper activityMapper,
                         CustomerService customerService,
                         UserService userService,
                         Clock clock) {
        this.ticketMapper = ticketMapper;
        this.activityMapper = activityMapper;
        this.customerService = customerService;
        this.userService = userService;
        this.clock = clock;
    }

    @Transactional
    public TicketDetail submit(AuthUser actor, CreateTicketRequest request) {
        Customer customer = customerService.requireActive(request.customerId());
        LocalDateTime now = LocalDateTime.now(clock);

        Ticket ticket = new Ticket();
        ticket.setTitle(request.title().trim());
        ticket.setDescription(request.description().trim());
        ticket.setStatus(TicketStatus.PENDING);
        ticket.setPriority(TicketPriority.valueOf(request.priority()));
        ticket.setCategory(TicketCategory.valueOf(request.category()));
        ticket.setCustomerId(customer.getId());
        ticket.setRequesterId(actor.id());
        ticket.setVersion(0);
        ticket.setCreatedAt(now);
        ticket.setUpdatedAt(now);
        ticketMapper.insert(ticket);

        // 单号依赖自增 id，用一次无 version 条件的 update 回填，避免把乐观锁计数打乱
        String ticketNo = "WO-" + now.format(TICKET_NO_DATE) + "-" + String.format("%04d", ticket.getId() % 10000);
        ticketMapper.update(null, Wrappers.<Ticket>lambdaUpdate()
                .eq(Ticket::getId, ticket.getId())
                .set(Ticket::getTicketNo, ticketNo));
        ticket.setTicketNo(ticketNo);

        addActivity(ticket.getId(), ActivityType.CREATED, null, TicketStatus.PENDING, actor.id(), "提交工单");
        return detail(actor, ticket.getId());
    }

    @Transactional(readOnly = true)
    public PageResult<TicketSummary> page(AuthUser actor, TicketFilter filter) {
        Long scope = actor.role() == Role.EMPLOYEE ? actor.id() : null;
        Page<Ticket> result = ticketMapper.selectPage(filter.toPage(), filter.toWrapper(scope));
        return PageResult.of(result, summaryMapper(result.getRecords()));
    }

    /**
     * 导出用：同样的筛选条件，同样的数据边界，只是不分页。超过上限直接拒绝，
     * 不做截断——截断会产出一份「看起来完整其实不全」的文件。
     */
    @Transactional(readOnly = true)
    public List<TicketSummary> listForExport(AuthUser actor, TicketFilter filter) {
        Long scope = actor.role() == Role.EMPLOYEE ? actor.id() : null;
        LambdaQueryWrapper<Ticket> wrapper = filter.toWrapper(scope);
        long total = ticketMapper.selectCount(wrapper);
        if (total > TicketFilter.MAX_EXPORT_ROWS) {
            throw new BusinessException(ErrorCode.INVALID_PARAM,
                    "筛选结果 %d 条，超过单次导出上限 %d 条，请先缩小范围"
                            .formatted(total, TicketFilter.MAX_EXPORT_ROWS));
        }
        List<Ticket> tickets = ticketMapper.selectPage(filter.toExportPage(), wrapper).getRecords();
        return tickets.stream().map(summaryMapper(tickets)).toList();
    }

    @Transactional(readOnly = true)
    public TicketDetail detail(AuthUser actor, Long id) {
        Ticket ticket = requireVisible(actor, id);
        List<TicketActivity> activities = activityMapper.selectList(
                Wrappers.<TicketActivity>lambdaQuery()
                        .eq(TicketActivity::getTicketId, id)
                        .orderByAsc(TicketActivity::getId));

        Set<Long> userIds = new HashSet<>();
        userIds.add(ticket.getRequesterId());
        if (ticket.getAssigneeId() != null) {
            userIds.add(ticket.getAssigneeId());
        }
        activities.forEach(a -> userIds.add(a.getOperatorId()));
        Map<Long, String> users = userService.displayNames(userIds);
        String customerName = customerService.names(List.of(ticket.getCustomerId())).get(ticket.getCustomerId());

        List<ActivityView> activityViews = activities.stream()
                .map(a -> ActivityView.of(a, nameOf(users, a.getOperatorId())))
                .toList();

        TicketSummary summary = TicketSummary.of(ticket, customerName,
                nameOf(users, ticket.getRequesterId()), nameOf(users, ticket.getAssigneeId()));

        return new TicketDetail(summary, ticket.getDescription(), ticket.getResolution(),
                ticket.getVersion(), activityViews, allowedActions(actor, ticket));
    }

    /**
     * 指派 / 认领。PENDING → IN_PROGRESS 走状态机；IN_PROGRESS 改派是管理员的特权。
     */
    @Transactional
    public TicketDetail assign(AuthUser actor, Long id, AssignRequest request) {
        Ticket ticket = requireVisible(actor, id);
        if (actor.role() == Role.EMPLOYEE) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "报单人不能指派工单");
        }
        Long targetId = request.assigneeId() == null ? actor.id() : request.assigneeId();
        if (actor.role() == Role.AGENT && !targetId.equals(actor.id())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "处理人只能认领给自己");
        }
        var assignee = userService.requireAssignable(targetId);

        TicketStatus from = ticket.getStatus();
        if (from == TicketStatus.PENDING) {
            ticket.setAssigneeId(targetId);
            ticket.setStatus(TicketStatus.IN_PROGRESS);
        } else if (from == TicketStatus.IN_PROGRESS || from == TicketStatus.RESOLVED) {
            if (actor.role() != Role.ADMIN) {
                throw new BusinessException(ErrorCode.FORBIDDEN, "只有管理员可以改派处理中或待确认的工单");
            }
            ticket.setAssigneeId(targetId);
        } else {
            throw new BusinessException(ErrorCode.INVALID_TRANSITION, "工单已结束，不能再指派");
        }

        ticket.setUpdatedAt(LocalDateTime.now(clock));
        updateOrConflict(ticket);
        addActivity(ticket.getId(), ActivityType.ASSIGNED, from, ticket.getStatus(), actor.id(),
                "指派给 " + assignee.getDisplayName() + (StringUtils.hasText(request.note()) ? "：" + request.note() : ""));
        return detail(actor, id);
    }

    /**
     * 状态流转。所有规则来自 {@link TicketTransition}，这里只做守卫与落库。
     */
    @Transactional
    public TicketDetail transition(AuthUser actor, Long id, TransitionRequest request) {
        Ticket ticket = requireVisible(actor, id);
        TicketStatus target = TicketStatus.valueOf(request.targetStatus());
        TicketTransition transition = TicketTransition.between(ticket.getStatus(), target)
                .orElseThrow(() -> new BusinessException(ErrorCode.INVALID_TRANSITION,
                        "%s 不能直接变为 %s".formatted(ticket.getStatus().label(), target.label())));

        if (!transition.allows(actor.role())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "当前角色不能执行「" + target.label() + "」");
        }
        assertOwnership(actor, ticket);

        LocalDateTime now = LocalDateTime.now(clock);
        TicketStatus from = ticket.getStatus();

        switch (transition) {
            case CLAIM -> {
                if (ticket.getAssigneeId() == null) {
                    if (actor.role() == Role.AGENT) {
                        ticket.setAssigneeId(actor.id());
                    } else {
                        throw new BusinessException(ErrorCode.BUSINESS_RULE_VIOLATION, "受理前必须先指派处理人");
                    }
                }
            }
            case RESOLVE -> {
                String resolution = StringUtils.hasText(request.resolution())
                        ? request.resolution().trim()
                        : ticket.getResolution();
                if (!StringUtils.hasText(resolution)) {
                    throw new BusinessException(ErrorCode.BUSINESS_RULE_VIOLATION, "处理结论不能为空");
                }
                ticket.setResolution(resolution);
                ticket.setResolvedAt(now);
            }
            case REJECT -> {
                if (!StringUtils.hasText(request.note())) {
                    throw new BusinessException(ErrorCode.BUSINESS_RULE_VIOLATION, "驳回必须说明原因");
                }
                ticket.setResolvedAt(null);
            }
            case CONFIRM, CANCEL_PENDING, CANCEL_IN_PROGRESS -> ticket.setClosedAt(now);
            case REOPEN -> ticket.setClosedAt(null);
        }

        ticket.setStatus(target);
        ticket.setUpdatedAt(now);
        updateOrConflict(ticket);

        addActivity(ticket.getId(), ActivityType.STATUS_CHANGED, from, target, actor.id(),
                StringUtils.hasText(request.note()) ? request.note() : target.label());
        return detail(actor, id);
    }

    @Transactional
    public TicketDetail comment(AuthUser actor, Long id, String note) {
        Ticket ticket = requireVisible(actor, id);
        addActivity(ticket.getId(), ActivityType.COMMENTED, ticket.getStatus(), ticket.getStatus(), actor.id(), note);
        ticket.setUpdatedAt(LocalDateTime.now(clock));
        ticketMapper.updateById(ticket);
        return detail(actor, id);
    }

    private void assertOwnership(AuthUser actor, Ticket ticket) {
        if (actor.role() == Role.EMPLOYEE && !actor.id().equals(ticket.getRequesterId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只能操作自己提交的工单");
        }
        if (actor.role() == Role.AGENT && ticket.getAssigneeId() != null
                && !actor.id().equals(ticket.getAssigneeId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "不是该工单的处理人");
        }
    }

    private Ticket requireVisible(AuthUser actor, Long id) {
        Ticket ticket = ticketMapper.selectById(id);
        if (ticket == null) {
            throw BusinessException.notFound("工单");
        }
        if (actor.role() == Role.EMPLOYEE && !actor.id().equals(ticket.getRequesterId())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "只能查看自己提交的工单");
        }
        return ticket;
    }

    private void updateOrConflict(Ticket ticket) {
        int rows = ticketMapper.updateById(ticket);
        if (rows == 0) {
            throw new BusinessException(ErrorCode.CONFLICT, "工单已被他人修改，请刷新后重试");
        }
    }

    private void addActivity(Long ticketId, ActivityType type, TicketStatus from, TicketStatus to,
                             Long operatorId, String note) {
        TicketActivity activity = new TicketActivity();
        activity.setTicketId(ticketId);
        activity.setType(type);
        activity.setFromStatus(from);
        activity.setToStatus(to);
        activity.setOperatorId(operatorId);
        activity.setNote(note);
        activity.setCreatedAt(LocalDateTime.now(clock));
        activityMapper.insert(activity);
    }

    private List<String> allowedActions(AuthUser actor, Ticket ticket) {
        List<String> actions = new ArrayList<>();
        for (TicketTransition transition : TicketTransition.values()) {
            if (transition.from() != ticket.getStatus() || !transition.allows(actor.role())) {
                continue;
            }
            if (actor.role() == Role.EMPLOYEE && !actor.id().equals(ticket.getRequesterId())) {
                continue;
            }
            if (actor.role() == Role.AGENT && ticket.getAssigneeId() != null
                    && !actor.id().equals(ticket.getAssigneeId())) {
                continue;
            }
            actions.add(transition.to().name());
        }
        return actions;
    }

    private static String nameOf(Map<Long, String> names, Long id) {
        return id == null ? null : names.get(id);
    }

    private java.util.function.Function<Ticket, TicketSummary> summaryMapper(List<Ticket> tickets) {
        Set<Long> customerIds = new HashSet<>();
        Set<Long> userIds = new HashSet<>();
        for (Ticket ticket : tickets) {
            customerIds.add(ticket.getCustomerId());
            userIds.add(ticket.getRequesterId());
            if (ticket.getAssigneeId() != null) {
                userIds.add(ticket.getAssigneeId());
            }
        }
        Map<Long, String> customers = customerService.names(customerIds);
        Map<Long, String> users = userService.displayNames(userIds);
        return ticket -> TicketSummary.of(ticket,
                customers.get(ticket.getCustomerId()),
                nameOf(users, ticket.getRequesterId()),
                nameOf(users, ticket.getAssigneeId()));
    }
}

