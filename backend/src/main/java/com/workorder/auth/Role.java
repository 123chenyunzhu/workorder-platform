package com.workorder.auth;

/**
 * 角色即权限边界：EMPLOYEE 只能碰自己的工单，AGENT 处理被指派的工单，ADMIN 管数据。
 */
public enum Role {

    EMPLOYEE("报单人"),
    AGENT("处理人"),
    ADMIN("管理员");

    private final String label;

    Role(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }

    public String authority() {
        return "ROLE_" + name();
    }

    public boolean isStaff() {
        return this == AGENT || this == ADMIN;
    }
}
