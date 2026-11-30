package com.workorder.ticket;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import lombok.Data;

import java.time.LocalDateTime;

/**
 * 不可变时间线。工单详情页读的就是它。
 */
@Data
@TableName("ticket_activity")
public class TicketActivity {

    @TableId(type = IdType.AUTO)
    private Long id;

    private Long ticketId;

    private ActivityType type;

    private TicketStatus fromStatus;

    private TicketStatus toStatus;

    private Long operatorId;

    private String note;

    private LocalDateTime createdAt;
}
