package com.workorder.ticket;

import com.workorder.auth.AuthUser;
import com.workorder.auth.Role;
import com.workorder.common.BusinessException;
import com.workorder.common.ErrorCode;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TicketAccessPolicyTest {

    private final TicketAccessPolicy policy = new TicketAccessPolicy();

    private final AuthUser employee = new AuthUser(4L, "employee1", "陈晓", Role.EMPLOYEE);
    private final AuthUser otherEmployee = new AuthUser(5L, "employee2", "王敏", Role.EMPLOYEE);
    private final AuthUser agent = new AuthUser(2L, "agent1", "李工", Role.AGENT);
    private final AuthUser otherAgent = new AuthUser(3L, "agent2", "赵工", Role.AGENT);
    private final AuthUser admin = new AuthUser(1L, "admin", "管理员", Role.ADMIN);

    private Ticket ticket(TicketStatus status, Long requesterId, Long assigneeId) {
        Ticket ticket = new Ticket();
        ticket.setId(1L);
        ticket.setStatus(status);
        ticket.setRequesterId(requesterId);
        ticket.setAssigneeId(assigneeId);
        return ticket;
    }

    @Test
    @DisplayName("数据边界：只有报单人有 scope，其余角色是 null")
    void visibilityScopeOnlyForEmployee() {
        assertThat(policy.visibilityScope(employee)).isEqualTo(4L);
        assertThat(policy.visibilityScope(agent)).isNull();
        assertThat(policy.visibilityScope(admin)).isNull();
    }

    @Test
    @DisplayName("报单人看不到别人的单，处理人与管理员都能看")
    void visibilityFollowsRequester() {
        Ticket own = ticket(TicketStatus.PENDING, 4L, null);
        Ticket others = ticket(TicketStatus.PENDING, 5L, null);

        assertThatCode(() -> policy.requireVisible(employee, own)).doesNotThrowAnyException();
        assertThatThrownBy(() -> policy.requireVisible(employee, others))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).errorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
        assertThatCode(() -> policy.requireVisible(agent, others)).doesNotThrowAnyException();
        assertThatCode(() -> policy.requireVisible(admin, others)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("归属校验：没人认领的单对处理人是开放的，那是接单入口")
    void unassignedTicketIsOpenToAgents() {
        assertThatCode(() -> policy.requireOwnership(agent, ticket(TicketStatus.PENDING, 5L, null)))
                .doesNotThrowAnyException();
        assertThatCode(() -> policy.requireOwnership(agent, ticket(TicketStatus.IN_PROGRESS, 5L, 2L)))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("归属校验：处理人动不了已经派给别人的单")
    void agentCannotOperateOthersTicket() {
        assertThatThrownBy(() -> policy.requireOwnership(otherAgent, ticket(TicketStatus.IN_PROGRESS, 5L, 2L)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("不是该工单的处理人");
    }

    @Test
    @DisplayName("归属校验：报单人动不了别人的单")
    void employeeCannotOperateOthersTicket() {
        assertThatThrownBy(() -> policy.requireOwnership(otherEmployee, ticket(TicketStatus.PENDING, 4L, null)))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("只能操作自己提交的工单");
        assertThatCode(() -> policy.requireOwnership(employee, ticket(TicketStatus.PENDING, 4L, null)))
                .doesNotThrowAnyException();
    }

    @Test
    @DisplayName("指派：报单人不能指派，处理人只能认领给自己，管理员随意")
    void assignTargetRules() {
        assertThatThrownBy(() -> policy.requireAssignable(employee, 2L))
                .hasMessageContaining("报单人不能指派工单");
        assertThatThrownBy(() -> policy.requireAssignable(agent, 3L))
                .hasMessageContaining("处理人只能认领给自己");
        assertThatCode(() -> policy.requireAssignable(agent, 2L)).doesNotThrowAnyException();
        assertThatCode(() -> policy.requireAssignable(admin, 3L)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("改派：只有管理员能动已经有处理人的单")
    void reassignIsAdminOnly() {
        assertThatCode(() -> policy.requireReassign(admin)).doesNotThrowAnyException();
        assertThatThrownBy(() -> policy.requireReassign(agent)).hasMessageContaining("只有管理员");
        assertThatThrownBy(() -> policy.requireReassign(employee)).hasMessageContaining("只有管理员");
    }

    @Test
    @DisplayName("可执行动作：报单人在 PENDING 只能撤销")
    void employeePendingTargets() {
        assertThat(policy.allowedTargets(employee, ticket(TicketStatus.PENDING, 4L, null)))
                .containsExactly(TicketStatus.CANCELLED);
    }

    @Test
    @DisplayName("可执行动作：报单人在 RESOLVED 能验收或驳回")
    void employeeResolvedTargets() {
        assertThat(policy.allowedTargets(employee, ticket(TicketStatus.RESOLVED, 4L, 2L)))
                .containsExactly(TicketStatus.CLOSED, TicketStatus.IN_PROGRESS);
    }

    @Test
    @DisplayName("可执行动作：处理人只能接自己视野内的单")
    void agentTargets() {
        assertThat(policy.allowedTargets(agent, ticket(TicketStatus.PENDING, 5L, null)))
                .containsExactly(TicketStatus.IN_PROGRESS);
        assertThat(policy.allowedTargets(otherAgent, ticket(TicketStatus.IN_PROGRESS, 5L, 2L)))
                .isEmpty();
    }

    @Test
    @DisplayName("可执行动作：管理员能把关闭的单重开")
    void adminReopensClosedTicket() {
        assertThat(policy.allowedTargets(admin, ticket(TicketStatus.CLOSED, 5L, 2L)))
                .containsExactly(TicketStatus.IN_PROGRESS);
    }

    @Test
    @DisplayName("可执行动作：终态且无权限时为空，前端据此隐藏按钮")
    void terminalTicketHasNoTargets() {
        assertThat(policy.allowedTargets(agent, ticket(TicketStatus.CANCELLED, 5L, 2L))).isEmpty();
    }
}
