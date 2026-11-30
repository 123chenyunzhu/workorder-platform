package com.workorder.ticket;

public enum TicketCategory {

    HARDWARE("硬件"),
    SOFTWARE("软件"),
    NETWORK("网络"),
    ACCOUNT("账号"),
    OTHER("其他");

    private final String label;

    TicketCategory(String label) {
        this.label = label;
    }

    public String label() {
        return label;
    }
}
