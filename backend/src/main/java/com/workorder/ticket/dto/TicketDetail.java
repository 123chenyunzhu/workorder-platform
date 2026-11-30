package com.workorder.ticket.dto;

import java.util.List;

public record TicketDetail(
        TicketSummary summary,
        String description,
        String resolution,
        Integer version,
        List<ActivityView> activities,
        List<String> allowedActions
) {
}
