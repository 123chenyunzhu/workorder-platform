package com.workorder.ticket.dto;

import com.workorder.common.validation.EnumValue;
import com.workorder.ticket.TicketCategory;
import com.workorder.ticket.TicketPriority;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record CreateTicketRequest(
        @NotBlank(message = "标题不能为空")
        @Size(max = 120, message = "标题最长 120 个字符")
        String title,

        @NotBlank(message = "问题描述不能为空")
        @Size(max = 4000, message = "描述最长 4000 个字符")
        String description,

        @NotBlank(message = "优先级不能为空")
        @EnumValue(value = TicketPriority.class, message = "优先级只能是 LOW/MEDIUM/HIGH/URGENT")
        String priority,

        @NotBlank(message = "分类不能为空")
        @EnumValue(value = TicketCategory.class, message = "分类只能是 HARDWARE/SOFTWARE/NETWORK/ACCOUNT/OTHER")
        String category,

        @NotNull(message = "客户不能为空")
        Long customerId
) {
}
