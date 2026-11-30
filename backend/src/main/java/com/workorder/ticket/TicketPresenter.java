package com.workorder.ticket;

import com.workorder.auth.AuthUser;
import com.workorder.auth.UserService;
import com.workorder.customer.CustomerService;
import com.workorder.ticket.dto.ActivityView;
import com.workorder.ticket.dto.TicketDetail;
import com.workorder.ticket.dto.TicketSummary;
import org.springframework.stereotype.Component;

import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * 把领域对象翻译成对外的视图：补上客户名与人名，带上状态/优先级/分类的中文 label，
 * 再按访问策略算出这张单当前可执行的动作。
 *
 * <p>此前「收集 id → 批量取名 → 组装 DTO」在 detail、列表、导出三条路径里各写了一遍，
 * 批量查询的边界也只存在于私有方法里；收进这个模块后，service 只负责取数据与落库。
 */
@Component
public class TicketPresenter {

    private final UserService userService;
    private final CustomerService customerService;
    private final TicketAccessPolicy accessPolicy;

    public TicketPresenter(UserService userService,
                           CustomerService customerService,
                           TicketAccessPolicy accessPolicy) {
        this.userService = userService;
        this.customerService = customerService;
        this.accessPolicy = accessPolicy;
    }

    /**
     * 列表与导出共用：一次批量取名，不在每条记录里单独查库。
     */
    public List<TicketSummary> summaries(List<Ticket> tickets) {
        if (tickets.isEmpty()) {
            return List.of();
        }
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
        return tickets.stream()
                .map(ticket -> TicketSummary.of(ticket,
                        nameOf(customers, ticket.getCustomerId()),
                        nameOf(users, ticket.getRequesterId()),
                        nameOf(users, ticket.getAssigneeId())))
                .toList();
    }

    /**
     * 详情：摘要 + 正文 + 时间线 + 可执行动作。时间线里出现过的操作人也要取到名字，
     * 否则换了人之后历史记录会显示成空白。
     */
    public TicketDetail detail(AuthUser actor, Ticket ticket, List<TicketActivity> activities) {
        Set<Long> userIds = new HashSet<>();
        userIds.add(ticket.getRequesterId());
        if (ticket.getAssigneeId() != null) {
            userIds.add(ticket.getAssigneeId());
        }
        activities.forEach(activity -> userIds.add(activity.getOperatorId()));

        Map<Long, String> users = userService.displayNames(userIds);
        String customerName = customerService.names(List.of(ticket.getCustomerId())).get(ticket.getCustomerId());

        List<ActivityView> activityViews = activities.stream()
                .map(activity -> ActivityView.of(activity, nameOf(users, activity.getOperatorId())))
                .toList();

        TicketSummary summary = TicketSummary.of(ticket, customerName,
                nameOf(users, ticket.getRequesterId()), nameOf(users, ticket.getAssigneeId()));

        List<String> actions = accessPolicy.allowedTargets(actor, ticket).stream()
                .map(Enum::name)
                .toList();

        return new TicketDetail(summary, ticket.getDescription(), ticket.getResolution(),
                ticket.getVersion(), activityViews, actions);
    }

    private static String nameOf(Map<Long, String> names, Long id) {
        return id == null ? null : names.get(id);
    }
}
