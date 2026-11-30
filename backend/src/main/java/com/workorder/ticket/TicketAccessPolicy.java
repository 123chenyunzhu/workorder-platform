package com.workorder.ticket;

import com.workorder.auth.AuthUser;
import com.workorder.auth.Role;
import com.workorder.common.BusinessException;
import com.workorder.common.ErrorCode;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

/**
 * 「谁能看、谁能动」的唯一判据。
 *
 * <p>工单的权限有三层：角色能做什么（{@link TicketTransition} 里写着），
 * 这个人和这张单有没有关系（这里判），以及数据边界（列表与导出只查自己报的）。
 * 这三层原先散在 service 的四个私有方法里，改一条规则要同时改列表、详情、指派、流转四处；
 * 收成一个模块后，service 只表达流程，不再自带 if。
 */
@Component
public class TicketAccessPolicy {

    /**
     * 列表与导出的数据边界：报单人只查自己提交的，处理人与管理员不受限。
     * 返回 null 表示「不设限」，交给查询层当作无此谓词。
     */
    public Long visibilityScope(AuthUser actor) {
        return actor.role() == Role.EMPLOYEE ? actor.id() : null;
    }

    public void requireVisible(AuthUser actor, Ticket ticket) {
        if (actor.role() == Role.EMPLOYEE && !actor.id().equals(ticket.getRequesterId())) {
            throw forbidden("只能查看自己提交的工单");
        }
    }

    /**
     * 改状态的归属校验：报单人只能动自己的单，处理人只能动已经派给自己的单。
     * 注意「没人认领」的单对处理人是开放的，那是接单的入口。
     */
    public void requireOwnership(AuthUser actor, Ticket ticket) {
        if (actor.role() == Role.EMPLOYEE && !actor.id().equals(ticket.getRequesterId())) {
            throw forbidden("只能操作自己提交的工单");
        }
        if (actor.role() == Role.AGENT && ticket.getAssigneeId() != null
                && !actor.id().equals(ticket.getAssigneeId())) {
            throw forbidden("不是该工单的处理人");
        }
    }

    /**
     * 指派与认领：报单人不能指派，处理人只能把单指给自己，管理员不受限。
     */
    public void requireAssignable(AuthUser actor, Long targetAssigneeId) {
        if (actor.role() == Role.EMPLOYEE) {
            throw forbidden("报单人不能指派工单");
        }
        if (actor.role() == Role.AGENT && !targetAssigneeId.equals(actor.id())) {
            throw forbidden("处理人只能认领给自己");
        }
    }

    /**
     * 改派：已经有处理人的工单换人，是管理员的事。
     */
    public void requireReassign(AuthUser actor) {
        if (actor.role() != Role.ADMIN) {
            throw forbidden("只有管理员可以改派处理中或待确认的工单");
        }
    }

    /**
     * 当前状态下，这个人还能把工单推到哪些状态。前端按钮直接由这份结果驱动。
     */
    public List<TicketStatus> allowedTargets(AuthUser actor, Ticket ticket) {
        List<TicketStatus> targets = new ArrayList<>();
        for (TicketTransition transition : TicketTransition.values()) {
            if (transition.from() != ticket.getStatus() || !transition.allows(actor.role())) {
                continue;
            }
            if (!canOperate(actor, ticket)) {
                continue;
            }
            targets.add(transition.to());
        }
        return List.copyOf(new LinkedHashSet<>(targets));
    }

    public boolean canView(AuthUser actor, Ticket ticket) {
        return actor.role() != Role.EMPLOYEE || actor.id().equals(ticket.getRequesterId());
    }

    private static boolean canOperate(AuthUser actor, Ticket ticket) {
        if (actor.role() == Role.EMPLOYEE) {
            return actor.id().equals(ticket.getRequesterId());
        }
        if (actor.role() == Role.AGENT) {
            return ticket.getAssigneeId() == null || actor.id().equals(ticket.getAssigneeId());
        }
        return true;
    }

    private static BusinessException forbidden(String message) {
        return new BusinessException(ErrorCode.FORBIDDEN, message);
    }
}
