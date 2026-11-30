package com.workorder.ticket.dto;

import jakarta.validation.constraints.Size;

/**
 * 指派/认领。{@code assigneeId} 为空表示处理人认领给自己。
 */
public record AssignRequest(
        Long assigneeId,

        @Size(max = 255, message = "说明最长 255 个字符")
        String note
) {
}
