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
import com.workorder.ticket.dto.AssignRequest;
import com.workorder.ticket.dto.CreateTicketRequest;
import com.workorder.ticket.dto.TicketDetail;
import com.workorder.ticket.dto.TicketSummary;
import com.workorder.ticket.dto.TransitionRequest;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.List;

/**
 * 工单上下文的唯一入口。状态机、权限守卫、乐观锁、时间线都关在这里，
 * controller 与导出都只跟这个接口打交道。
 */
@Service
public class TicketService {

    private static final DateTimeFormatter TICKET_NO_DATE = DateTimeFormatter.ofPattern("yyyyMMdd");

    /** 幂等键上限，与 ticket.client_request_id 列宽一致 */
    private static final int MAX_REQUEST_KEY_LENGTH = 64;

    /** 没带幂等键时的兜底窗口：同一个报单人在 60 秒内提交相同内容视为重放 */
    private static final Duration SUBMIT_DEDUPE_WINDOW = Duration.ofSeconds(60);

    private final TicketMapper ticketMapper;
    private final TicketActivityMapper activityMapper;
    private final CustomerService customerService;
    private final UserService userService;
    private final TicketAccessPolicy accessPolicy;
    private final TicketPresenter presenter;
    private final Clock clock;

    public TicketService(TicketMapper ticketMapper,
                         TicketActivityMapper activityMapper,
                         CustomerService customerService,
                         UserService userService,
                         TicketAccessPolicy accessPolicy,
                         TicketPresenter presenter,
                         Clock clock) {
        this.ticketMapper = ticketMapper;
        this.activityMapper = activityMapper;
        this.customerService = customerService;
        this.userService = userService;
        this.accessPolicy = accessPolicy;
        this.presenter = presenter;
        this.clock = clock;
    }

    @Transactional
    public TicketDetail submit(AuthUser actor, CreateTicketRequest request, String idempotencyKey) {
        String requestKey = StringUtils.hasText(idempotencyKey) ? idempotencyKey.trim() : null;
        if (requestKey != null && requestKey.length() > MAX_REQUEST_KEY_LENGTH) {
            throw new BusinessException(ErrorCode.INVALID_PARAM,
                    "Idempotency-Key 最长 " + MAX_REQUEST_KEY_LENGTH + " 个字符");
        }

        // 先看是不是同一意图的重放：带键按 (报单人, 键) 命中，没带键按 60 秒窗口内的相同内容兜底
        Ticket replay = findReplay(actor, request, requestKey);
        if (replay != null) {
            return detail(actor, replay.getId());
        }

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
        ticket.setClientRequestId(requestKey);
        ticket.setVersion(0);
        ticket.setCreatedAt(now);
        ticket.setUpdatedAt(now);
        try {
            ticketMapper.insert(ticket);
        } catch (DuplicateKeyException concurrent) {
            // 两个请求同时过了上面的查重：唯一索引只会放行一个，另一个把赢家的单返回
            Ticket winner = findByRequestKey(actor.id(), requestKey);
            if (winner != null) {
                return detail(actor, winner.getId());
            }
            throw concurrent;
        }

        // 单号依赖自增 id，用一次无 version 条件的 update 回填，避免把乐观锁计数打乱。
        // 不能对 id 取模：同一天累计到第 1 万单后序号回绕，与已有单号撞 uk_ticket_no，接口直接 500。
        // 宽度交给 %04d 自己撑开（100000 就是 6 位），唯一性则完全由自增 id 保证。
        String ticketNo = "WO-" + now.format(TICKET_NO_DATE) + "-" + String.format("%04d", ticket.getId());
        ticketMapper.update(null, Wrappers.<Ticket>lambdaUpdate()
                .eq(Ticket::getId, ticket.getId())
                .set(Ticket::getTicketNo, ticketNo));
        ticket.setTicketNo(ticketNo);

        addActivity(ticket.getId(), ActivityType.CREATED, null, TicketStatus.PENDING, actor.id(), "提交工单");
        return detail(actor, ticket.getId());
    }

    @Transactional(readOnly = true)
    public PageResult<TicketSummary> page(AuthUser actor, TicketFilter filter) {
        Long scope = accessPolicy.visibilityScope(actor);
        Page<Ticket> result = ticketMapper.selectPage(filter.toPage(), filter.toWrapper(scope));
        return PageResult.of(result, presenter.summaries(result.getRecords()));
    }

    /**
     * 导出用：同样的筛选条件，同样的数据边界，只是不分页。超过上限直接拒绝，
     * 不做截断——截断会产出一份「看起来完整其实不全」的文件。
     */
    @Transactional(readOnly = true)
    public List<TicketSummary> listForExport(AuthUser actor, TicketFilter filter) {
        Long scope = accessPolicy.visibilityScope(actor);
        LambdaQueryWrapper<Ticket> wrapper = filter.toWrapper(scope);
        long total = ticketMapper.selectCount(wrapper);
        if (total > TicketFilter.MAX_EXPORT_ROWS) {
            throw new BusinessException(ErrorCode.INVALID_PARAM,
                    "筛选结果 %d 条，超过单次导出上限 %d 条，请先缩小范围"
                            .formatted(total, TicketFilter.MAX_EXPORT_ROWS));
        }
        List<Ticket> tickets = ticketMapper.selectPage(filter.toExportPage(), wrapper).getRecords();
        return presenter.summaries(tickets);
    }

    @Transactional(readOnly = true)
    public TicketDetail detail(AuthUser actor, Long id) {
        Ticket ticket = requireVisible(actor, id);
        List<TicketActivity> activities = activityMapper.selectList(
                Wrappers.<TicketActivity>lambdaQuery()
                        .eq(TicketActivity::getTicketId, id)
                        .orderByAsc(TicketActivity::getId));
        return presenter.detail(actor, ticket, activities);
    }

    /**
     * 指派 / 认领。PENDING → IN_PROGRESS 走状态机；IN_PROGRESS 改派是管理员的特权。
     */
    @Transactional
    public TicketDetail assign(AuthUser actor, Long id, AssignRequest request) {
        Ticket ticket = requireVisible(actor, id);
        Long targetId = request.assigneeId() == null ? actor.id() : request.assigneeId();
        accessPolicy.requireAssignable(actor, targetId);
        var assignee = userService.requireAssignable(targetId);

        TicketStatus from = ticket.getStatus();
        if (from == TicketStatus.PENDING) {
            ticket.setAssigneeId(targetId);
            ticket.setStatus(TicketStatus.IN_PROGRESS);
        } else if (from == TicketStatus.IN_PROGRESS || from == TicketStatus.RESOLVED) {
            accessPolicy.requireReassign(actor);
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
        accessPolicy.requireOwnership(actor, ticket);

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

    /**
     * 判断这次提交是不是已受理过的重放。带幂等键比键；没带键比内容，窗口 {@link #SUBMIT_DEDUPE_WINDOW}。
     */
    private Ticket findReplay(AuthUser actor, CreateTicketRequest request, String requestKey) {
        if (requestKey != null) {
            return findByRequestKey(actor.id(), requestKey);
        }
        return ticketMapper.selectOne(Wrappers.<Ticket>lambdaQuery()
                .eq(Ticket::getRequesterId, actor.id())
                .eq(Ticket::getTitle, request.title().trim())
                .eq(Ticket::getDescription, request.description().trim())
                .ge(Ticket::getCreatedAt, LocalDateTime.now(clock).minus(SUBMIT_DEDUPE_WINDOW))
                .orderByDesc(Ticket::getId)
                .last("LIMIT 1"));
    }

    private Ticket findByRequestKey(Long requesterId, String requestKey) {
        if (requestKey == null) {
            return null;
        }
        return ticketMapper.selectOne(Wrappers.<Ticket>lambdaQuery()
                .eq(Ticket::getRequesterId, requesterId)
                .eq(Ticket::getClientRequestId, requestKey)
                .last("LIMIT 1"));
    }

    private Ticket requireVisible(AuthUser actor, Long id) {
        Ticket ticket = ticketMapper.selectById(id);
        if (ticket == null) {
            throw BusinessException.notFound("工单");
        }
        accessPolicy.requireVisible(actor, ticket);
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
}

