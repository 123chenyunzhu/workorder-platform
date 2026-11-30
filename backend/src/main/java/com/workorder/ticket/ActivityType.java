package com.workorder.ticket;

public enum ActivityType {

    CREATED("创建"),
    ASSIGNED("指派"),
    STATUS_CHANGED("流转"),
    COMMENTED("评论");

    private final String label;

    ActivityType(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
