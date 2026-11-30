package com.workorder.ticket.dto;

import com.workorder.ticket.Ticket;
import com.workorder.ticket.TicketCategory;
import com.workorder.ticket.TicketPriority;
import com.workorder.ticket.TicketStatus;

import java.time.LocalDateTime;

public record TicketSummary(
        Long id,
        String ticketNo,
        String title,
        String status,
        String statusLabel,
        String priority,
        String priorityLabel,
        String category,
        String categoryLabel,
        Long customerId,
        String customerName,
        Long requesterId,
        String requesterName,
        Long assigneeId,
        String assigneeName,
        LocalDateTime createdAt,
        LocalDateTime updatedAt
) {

    public static TicketSummary of(Ticket ticket, String customerName, String requesterName, String assigneeName) {
        TicketStatus status = ticket.getStatus();
        TicketPriority priority = ticket.getPriority();
        TicketCategory category = ticket.getCategory();
        return new TicketSummary(
                ticket.getId(), ticket.getTicketNo(), ticket.getTitle(),
                status.name(), status.label(),
                priority == null ? null : priority.name(), priority == null ? null : priority.label(),
                category == null ? null : category.name(), category == null ? null : category.label(),
                ticket.getCustomerId(), customerName,
                ticket.getRequesterId(), requesterName,
                ticket.getAssigneeId(), assigneeName,
                ticket.getCreatedAt(), ticket.getUpdatedAt());
    }
}
