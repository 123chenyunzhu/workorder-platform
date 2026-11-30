package com.workorder.ticket;

import com.workorder.auth.Role;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.MethodSource;

import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;

class TicketTransitionTest {

    static Stream<Arguments> legalEdges() {
        return Stream.of(
                Arguments.of(TicketStatus.PENDING, TicketStatus.IN_PROGRESS, Role.AGENT),
                Arguments.of(TicketStatus.PENDING, TicketStatus.IN_PROGRESS, Role.ADMIN),
                Arguments.of(TicketStatus.PENDING, TicketStatus.CANCELLED, Role.EMPLOYEE),
                Arguments.of(TicketStatus.PENDING, TicketStatus.CANCELLED, Role.ADMIN),
                Arguments.of(TicketStatus.IN_PROGRESS, TicketStatus.RESOLVED, Role.AGENT),
                Arguments.of(TicketStatus.IN_PROGRESS, TicketStatus.RESOLVED, Role.ADMIN),
                Arguments.of(TicketStatus.IN_PROGRESS, TicketStatus.CANCELLED, Role.ADMIN),
                Arguments.of(TicketStatus.RESOLVED, TicketStatus.CLOSED, Role.EMPLOYEE),
                Arguments.of(TicketStatus.RESOLVED, TicketStatus.CLOSED, Role.ADMIN),
                Arguments.of(TicketStatus.RESOLVED, TicketStatus.IN_PROGRESS, Role.EMPLOYEE),
                Arguments.of(TicketStatus.RESOLVED, TicketStatus.IN_PROGRESS, Role.ADMIN),
                Arguments.of(TicketStatus.CLOSED, TicketStatus.IN_PROGRESS, Role.ADMIN)
        );
    }

    @ParameterizedTest(name = "{0} -> {1} 对 {2} 合法")
    @MethodSource("legalEdges")
    @DisplayName("转移表允许的边与角色都必须通过")
    void legalEdgesAreAllowed(TicketStatus from, TicketStatus to, Role role) {
        assertThat(TicketTransition.between(from, to))
                .hasValueSatisfying(transition -> assertThat(transition.allows(role)).isTrue());
    }

    static Stream<Arguments> illegalEdges() {
        return Stream.of(
                Arguments.of(TicketStatus.PENDING, TicketStatus.RESOLVED),
                Arguments.of(TicketStatus.PENDING, TicketStatus.CLOSED),
                Arguments.of(TicketStatus.IN_PROGRESS, TicketStatus.PENDING),
                Arguments.of(TicketStatus.IN_PROGRESS, TicketStatus.CLOSED),
                Arguments.of(TicketStatus.RESOLVED, TicketStatus.PENDING),
                Arguments.of(TicketStatus.RESOLVED, TicketStatus.CANCELLED),
                Arguments.of(TicketStatus.CLOSED, TicketStatus.PENDING),
                Arguments.of(TicketStatus.CLOSED, TicketStatus.RESOLVED),
                Arguments.of(TicketStatus.CANCELLED, TicketStatus.IN_PROGRESS),
                Arguments.of(TicketStatus.PENDING, TicketStatus.PENDING)
        );
    }

    @ParameterizedTest(name = "{0} -> {1} 不存在")
    @MethodSource("illegalEdges")
    @DisplayName("表里没有的边一律拒绝，不靠 service 兜底")
    void illegalEdgesAreRejected(TicketStatus from, TicketStatus to) {
        assertThat(TicketTransition.between(from, to)).isEmpty();
    }

    @Test
    @DisplayName("报单人不能接单，处理人不能取消处理中的工单")
    void roleGuardsAreExplicit() {
        assertThat(TicketTransition.CLAIM.allows(Role.EMPLOYEE)).isFalse();
        assertThat(TicketTransition.CANCEL_IN_PROGRESS.allows(Role.AGENT)).isFalse();
        assertThat(TicketTransition.REOPEN.allows(Role.AGENT)).isFalse();
        assertThat(TicketTransition.RESOLVE.allows(Role.EMPLOYEE)).isFalse();
    }

    @ParameterizedTest
    @EnumSource(Role.class)
    @DisplayName("每条边的角色集合都不为空，避免出现谁都点不动的死状态")
    void everyEdgeHasAtLeastOneRole(Role role) {
        assertThat(TicketTransition.values())
                .allSatisfy(transition -> assertThat(transition.allowedRoles()).isNotEmpty());
        assertThat(role).isNotNull();
    }

    @Test
    @DisplayName("终态判定只有 CLOSED 与 CANCELLED")
    void terminalStates() {
        assertThat(TicketTransition.isTerminal(TicketStatus.CLOSED)).isTrue();
        assertThat(TicketTransition.isTerminal(TicketStatus.CANCELLED)).isTrue();
        assertThat(TicketTransition.isTerminal(TicketStatus.RESOLVED)).isFalse();
    }
}
