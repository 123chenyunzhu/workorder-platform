package com.workorder.ticket.dto;

import com.workorder.common.validation.EnumValue;
import com.workorder.ticket.TicketStatus;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TransitionRequest(
        @NotBlank(message = "目标状态不能为空")
        @EnumValue(value = TicketStatus.class, message = "目标状态只能是 PENDING/IN_PROGRESS/RESOLVED/CLOSED/CANCELLED")
        String targetStatus,

        @Size(max = 2000, message = "处理结论最长 2000 个字符")
        String resolution,

        @Size(max = 1000, message = "说明最长 1000 个字符")
        String note
) {
}
