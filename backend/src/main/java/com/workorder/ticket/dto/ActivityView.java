package com.workorder.ticket.dto;

import com.workorder.ticket.ActivityType;
import com.workorder.ticket.TicketActivity;
import com.workorder.ticket.TicketStatus;

import java.time.LocalDateTime;

public record ActivityView(Long id, String type, String typeLabel,
                           String fromStatus, String toStatus,
                           Long operatorId, String operatorName,
                           String note, LocalDateTime createdAt) {

    public static ActivityView of(TicketActivity activity, String operatorName) {
        return new ActivityView(
                activity.getId(),
                activity.getType().name(),
                activity.getType().label(),
                activity.getFromStatus() == null ? null : activity.getFromStatus().name(),
                activity.getToStatus() == null ? null : activity.getToStatus().name(),
                activity.getOperatorId(),
                operatorName,
                activity.getNote(),
                activity.getCreatedAt());
    }

    public static ActivityView of(TicketActivity activity) {
        return of(activity, null);
    }

    public static String label(TicketStatus status) {
        return status == null ? null : status.label();
    }
}
