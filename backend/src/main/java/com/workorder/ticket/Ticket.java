package com.workorder.ticket;

import com.baomidou.mybatisplus.annotation.IdType;
import com.baomidou.mybatisplus.annotation.TableId;
import com.baomidou.mybatisplus.annotation.TableName;
import com.baomidou.mybatisplus.annotation.Version;
import lombok.Data;

import java.time.LocalDateTime;

@Data
@TableName("ticket")
public class Ticket {

    @TableId(type = IdType.AUTO)
    private Long id;

    /** 对外的单号，形如 WO-000123 */
    private String ticketNo;

    private String title;

    private String description;

    private TicketStatus status;

    private TicketPriority priority;

    private TicketCategory category;

    private Long customerId;

    private Long requesterId;

    /** 客户端幂等键（Idempotency-Key），同一报单人内唯一；为空表示客户端没带 */
    private String clientRequestId;

    private Long assigneeId;

    /** 进入 RESOLVED 时必填 */
    private String resolution;

    /** 乐观锁：并发流转时只有一个能成功 */
    @Version
    private Integer version;

    private LocalDateTime createdAt;

    private LocalDateTime updatedAt;

    private LocalDateTime resolvedAt;

    private LocalDateTime closedAt;
}
