package com.workorder.ticket;

/**
 * 工单的五态。状态本身不带规则，规则在 {@link TicketTransition} 里。
 */
public enum TicketStatus {

    PENDING("待受理"),
    IN_PROGRESS("处理中"),
    RESOLVED("待确认"),
    CLOSED("已关闭"),
    CANCELLED("已取消");

    private final String label;

    TicketStatus(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public boolean isOpen() {
        return this == PENDING || this == IN_PROGRESS;
    }
}
