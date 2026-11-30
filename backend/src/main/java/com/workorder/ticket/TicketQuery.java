package com.workorder.ticket;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.OrderItem;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.workorder.common.BusinessException;
import com.workorder.common.ErrorCode;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 列表与导出共用的一套查询条件。把「条件 → SQL」的翻译收在一个地方：
 * controller 只负责收参数，导出不用再复制一遍筛选逻辑。
 */
public record TicketQuery(
        int page,
        int size,
        TicketStatus status,
        TicketPriority priority,
        TicketCategory category,
        Long customerId,
        Long assigneeId,
        String keyword,
        LocalDateTime createdFrom,
        LocalDateTime createdTo,
        String sortBy,
        String sortDir
) {

    /** 排序字段白名单：前端传来的任何字符串都只能落在这三列上，杜绝 order by 注入 */
    private static final Map<String, String> SORTABLE = Map.of(
            "createdAt", "created_at",
            "updatedAt", "updated_at",
            "ticketNo", "ticket_no"
    );

    private static final int MAX_PAGE_SIZE = 100;

    public Page<Ticket> toPage() {
        Page<Ticket> pageRequest = new Page<>(Math.max(page, 1), Math.min(Math.max(size, 1), MAX_PAGE_SIZE));
        String column = SORTABLE.getOrDefault(sortBy == null ? "" : sortBy, "created_at");
        boolean asc = "asc".equalsIgnoreCase(sortDir);
        pageRequest.setOrders(List.of(
                asc ? OrderItem.asc(column) : OrderItem.desc(column),
                OrderItem.desc("id")));
        return pageRequest;
    }

    /**
     * @param requesterScope 非空时只查该报单人的工单（EMPLOYEE 的数据边界）
     */
    public LambdaQueryWrapper<Ticket> toWrapper(Long requesterScope) {
        LambdaQueryWrapper<Ticket> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(requesterScope != null, Ticket::getRequesterId, requesterScope)
                .eq(status != null, Ticket::getStatus, status)
                .eq(priority != null, Ticket::getPriority, priority)
                .eq(category != null, Ticket::getCategory, category)
                .eq(customerId != null, Ticket::getCustomerId, customerId)
                .eq(assigneeId != null, Ticket::getAssigneeId, assigneeId)
                .ge(createdFrom != null, Ticket::getCreatedAt, createdFrom)
                .le(createdTo != null, Ticket::getCreatedAt, createdTo);
        if (StringUtils.hasText(keyword)) {
            String kw = keyword.trim();
            wrapper.and(w -> w.like(Ticket::getTitle, kw)
                    .or().like(Ticket::getTicketNo, kw)
                    .or().like(Ticket::getDescription, kw));
        }
        return wrapper;
    }

    public static TicketQuery of(int page, int size, String status, String priority, String category,
                                 Long customerId, Long assigneeId, String keyword,
                                 LocalDateTime createdFrom, LocalDateTime createdTo,
                                 String sortBy, String sortDir) {
        return new TicketQuery(page, size,
                parse(TicketStatus.class, status, "status"),
                parse(TicketPriority.class, priority, "priority"),
                parse(TicketCategory.class, category, "category"),
                customerId, assigneeId, keyword, createdFrom, createdTo, sortBy, sortDir);
    }

    /**
     * 非法枚举值必须是 400，而不是让 {@code Enum.valueOf} 抛 IllegalArgumentException 变成 500。
     */
    private static <E extends Enum<E>> E parse(Class<E> type, String raw, String field) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Enum.valueOf(type, raw.trim());
        } catch (IllegalArgumentException ex) {
            throw new BusinessException(ErrorCode.INVALID_PARAM, field + " 取值不合法：" + raw);
        }
    }
}
