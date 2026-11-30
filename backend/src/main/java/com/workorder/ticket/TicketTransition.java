package com.workorder.ticket;

import com.workorder.auth.Role;

import java.util.Arrays;
import java.util.Optional;
import java.util.Set;

/**
 * 状态机：唯一一处定义「谁能把哪个状态推到哪个状态」。
 *
 * <p>service 不再写 {@code if (status == ... && role == ...)}，只查这张表 + 校验前置条件。
 * 新增一条流转 = 在这里加一行，测试也随之多一组参数化断言。
 */
public enum TicketTransition {

    /** 接单：处理人认领，或管理员指派 */
    CLAIM(TicketStatus.PENDING, TicketStatus.IN_PROGRESS, Set.of(Role.AGENT, Role.ADMIN)),

    /** 报单人在受理前撤销 */
    CANCEL_PENDING(TicketStatus.PENDING, TicketStatus.CANCELLED, Set.of(Role.EMPLOYEE, Role.ADMIN)),

    /** 处理人给出结论 */
    RESOLVE(TicketStatus.IN_PROGRESS, TicketStatus.RESOLVED, Set.of(Role.AGENT, Role.ADMIN)),

    /** 处理中由管理员终止 */
    CANCEL_IN_PROGRESS(TicketStatus.IN_PROGRESS, TicketStatus.CANCELLED, Set.of(Role.ADMIN)),

    /** 报单人验收 */
    CONFIRM(TicketStatus.RESOLVED, TicketStatus.CLOSED, Set.of(Role.EMPLOYEE, Role.ADMIN)),

    /** 报人驳回：结论不成立，退回处理中 */
    REJECT(TicketStatus.RESOLVED, TicketStatus.IN_PROGRESS, Set.of(Role.EMPLOYEE, Role.ADMIN)),

    /** 管理员重开已关闭的工单 */
    REOPEN(TicketStatus.CLOSED, TicketStatus.IN_PROGRESS, Set.of(Role.ADMIN));

    private final TicketStatus from;
    private final TicketStatus to;
    private final Set<Role> allowedRoles;

    TicketTransition(TicketStatus from, TicketStatus to, Set<Role> allowedRoles) {
        this.from = from;
        this.to = to;
        this.allowedRoles = allowedRoles;
    }

    public TicketStatus from() {
        return from;
    }

    public TicketStatus to() {
        return to;
    }

    public Set<Role> allowedRoles() {
        return allowedRoles;
    }

    public boolean allows(Role role) {
        return allowedRoles.contains(role);
    }

    public static Optional<TicketTransition> between(TicketStatus from, TicketStatus to) {
        return Arrays.stream(values())
                .filter(t -> t.from == from && t.to == to)
                .findFirst();
    }

    public static boolean isTerminal(TicketStatus status) {
        return status == TicketStatus.CLOSED || status == TicketStatus.CANCELLED;
    }
}
