package com.workorder.ticket;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.OrderItem;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.workorder.common.BusinessException;
import com.workorder.common.ErrorCode;
import com.workorder.common.LikePattern;
import io.swagger.v3.oas.annotations.media.Schema;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

/**
 * 工单列表与导出共用的一套筛选条件。
 *
 * <p>它是查询参数进入系统的唯一入口：HTTP 参数先绑到这个对象上，再被 {@link #validated()} 归一化
 * （枚举、排序白名单、分页边界、关键词去空白）。非法取值一律 400，不静默兜底——静默回落会让
 * 前端以为自己筛过了。归一化之后，这个对象只回答两件事：分页长什么样（{@link #toPage()}）
 * 与条件长什么样（{@link #toWrapper(Long)}），controller 和导出口都不再各自拼一遍条件。
 */
public final class TicketFilter {

    public static final int DEFAULT_PAGE_SIZE = 10;
    public static final int MAX_PAGE_SIZE = 100;
    public static final int MAX_EXPORT_ROWS = 5_000;

    private static final String SORTABLE_HINT = "createdAt/updatedAt/ticketNo";
    private static final Map<String, String> SORTABLE = Map.of(
            "createdAt", "created_at",
            "updatedAt", "updated_at",
            "ticketNo", "ticket_no");
    private static final String DEFAULT_SORT_COLUMN = "created_at";

    @Schema(description = "页码，从 1 开始", defaultValue = "1")
    private Integer page;

    @Schema(description = "每页条数，1..100", defaultValue = "10")
    private Integer size;

    @Schema(description = "工单状态", allowableValues = {"PENDING", "IN_PROGRESS", "RESOLVED", "CLOSED", "CANCELLED"})
    private String status;

    @Schema(description = "优先级", allowableValues = {"LOW", "MEDIUM", "HIGH", "URGENT"})
    private String priority;

    @Schema(description = "分类", allowableValues = {"HARDWARE", "SOFTWARE", "NETWORK", "ACCOUNT", "OTHER"})
    private String category;

    @Schema(description = "客户 id")
    private Long customerId;

    @Schema(description = "处理人 id")
    private Long assigneeId;

    @Schema(description = "标题 / 单号 / 描述 的模糊关键词")
    private String keyword;

    @Schema(description = "创建时间下界，ISO-8601")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime createdFrom;

    @Schema(description = "创建时间上界，ISO-8601")
    @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME)
    private LocalDateTime createdTo;

    @Schema(description = "排序字段，只支持 createdAt/updatedAt/ticketNo")
    private String sortBy;

    @Schema(description = "排序方向 asc/desc，默认 desc")
    private String sortDir;

    private boolean resolved;
    private TicketStatus statusValue;
    private TicketPriority priorityValue;
    private TicketCategory categoryValue;
    private int resolvedPage = 1;
    private int resolvedSize = DEFAULT_PAGE_SIZE;
    private String sortColumn = DEFAULT_SORT_COLUMN;
    private boolean sortAscending;
    private String keywordValue;

    /**
     * 校验并归一化，幂等。非法输入抛 {@link ErrorCode#INVALID_PARAM}，由全局异常出口变成 400。
     */
    public TicketFilter validated() {
        if (resolved) {
            return this;
        }
        statusValue = parse(TicketStatus.class, status, "status");
        priorityValue = parse(TicketPriority.class, priority, "priority");
        categoryValue = parse(TicketCategory.class, category, "category");

        resolvedPage = page == null ? 1 : page;
        if (resolvedPage < 1) {
            throw invalid("page 必须从 1 开始，收到 " + page);
        }
        resolvedSize = size == null ? DEFAULT_PAGE_SIZE : size;
        if (resolvedSize < 1 || resolvedSize > MAX_PAGE_SIZE) {
            throw invalid("size 必须在 1.." + MAX_PAGE_SIZE + " 之间，收到 " + size);
        }

        sortColumn = resolveSortColumn(sortBy);
        sortAscending = resolveAscending(sortDir);
        keywordValue = StringUtils.hasText(keyword) ? LikePattern.literal(keyword.trim()) : null;
        resolved = true;
        return this;
    }

    public Page<Ticket> toPage() {
        validated();
        Page<Ticket> request = new Page<>(resolvedPage, resolvedSize);
        request.setOrders(orders());
        return request;
    }

    /**
     * 导出用：同样的条件、同样的数据边界，只是不分页。
     */
    public Page<Ticket> toExportPage() {
        validated();
        Page<Ticket> request = new Page<>(1, MAX_EXPORT_ROWS);
        request.setSearchCount(false);
        request.setOrders(orders());
        return request;
    }

    /**
     * @param requesterId 非空时只查该报单人的工单（EMPLOYEE 的数据边界）
     */
    public LambdaQueryWrapper<Ticket> toWrapper(Long requesterId) {
        validated();
        LambdaQueryWrapper<Ticket> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(requesterId != null, Ticket::getRequesterId, requesterId)
                .eq(statusValue != null, Ticket::getStatus, statusValue)
                .eq(priorityValue != null, Ticket::getPriority, priorityValue)
                .eq(categoryValue != null, Ticket::getCategory, categoryValue)
                .eq(customerId != null, Ticket::getCustomerId, customerId)
                .eq(assigneeId != null, Ticket::getAssigneeId, assigneeId)
                .ge(createdFrom != null, Ticket::getCreatedAt, createdFrom)
                .le(createdTo != null, Ticket::getCreatedAt, createdTo);
        if (keywordValue != null) {
            wrapper.and(w -> w.like(Ticket::getTitle, keywordValue)
                    .or().like(Ticket::getTicketNo, keywordValue)
                    .or().like(Ticket::getDescription, keywordValue));
        }
        return wrapper;
    }

    /**
     * 导出口不分页：丢掉页码与页大小，其余筛选与排序原样保留。
     */
    public TicketFilter forExport() {
        TicketFilter copy = new TicketFilter();
        copy.status = status;
        copy.priority = priority;
        copy.category = category;
        copy.customerId = customerId;
        copy.assigneeId = assigneeId;
        copy.keyword = keyword;
        copy.createdFrom = createdFrom;
        copy.createdTo = createdTo;
        copy.sortBy = sortBy;
        copy.sortDir = sortDir;
        return copy;
    }

    private List<OrderItem> orders() {
        return List.of(
                sortAscending ? OrderItem.asc(sortColumn) : OrderItem.desc(sortColumn),
                OrderItem.desc("id"));
    }

    private static String resolveSortColumn(String raw) {
        if (!StringUtils.hasText(raw)) {
            return DEFAULT_SORT_COLUMN;
        }
        String column = SORTABLE.get(raw.trim());
        if (column == null) {
            throw invalid("sortBy 只支持 " + SORTABLE_HINT + "，收到 " + raw);
        }
        return column;
    }

    private static boolean resolveAscending(String raw) {
        if (!StringUtils.hasText(raw)) {
            return false;
        }
        String dir = raw.trim();
        if ("asc".equalsIgnoreCase(dir)) {
            return true;
        }
        if ("desc".equalsIgnoreCase(dir)) {
            return false;
        }
        throw invalid("sortDir 只支持 asc/desc，收到 " + raw);
    }

    private static <E extends Enum<E>> E parse(Class<E> type, String raw, String field) {
        if (!StringUtils.hasText(raw)) {
            return null;
        }
        try {
            return Enum.valueOf(type, raw.trim());
        } catch (IllegalArgumentException ex) {
            throw invalid(field + " 取值不合法：" + raw);
        }
    }

    private static BusinessException invalid(String message) {
        return new BusinessException(ErrorCode.INVALID_PARAM, message);
    }

    public Integer getPage() {
        return page;
    }

    public void setPage(Integer page) {
        this.page = page;
    }

    public Integer getSize() {
        return size;
    }

    public void setSize(Integer size) {
        this.size = size;
    }

    public String getStatus() {
        return status;
    }

    public void setStatus(String status) {
        this.status = status;
    }

    public String getPriority() {
        return priority;
    }

    public void setPriority(String priority) {
        this.priority = priority;
    }

    public String getCategory() {
        return category;
    }

    public void setCategory(String category) {
        this.category = category;
    }

    public Long getCustomerId() {
        return customerId;
    }

    public void setCustomerId(Long customerId) {
        this.customerId = customerId;
    }

    public Long getAssigneeId() {
        return assigneeId;
    }

    public void setAssigneeId(Long assigneeId) {
        this.assigneeId = assigneeId;
    }

    public String getKeyword() {
        return keyword;
    }

    public void setKeyword(String keyword) {
        this.keyword = keyword;
    }

    public LocalDateTime getCreatedFrom() {
        return createdFrom;
    }

    public void setCreatedFrom(LocalDateTime createdFrom) {
        this.createdFrom = createdFrom;
    }

    public LocalDateTime getCreatedTo() {
        return createdTo;
    }

    public void setCreatedTo(LocalDateTime createdTo) {
        this.createdTo = createdTo;
    }

    public String getSortBy() {
        return sortBy;
    }

    public void setSortBy(String sortBy) {
        this.sortBy = sortBy;
    }

    public String getSortDir() {
        return sortDir;
    }

    public void setSortDir(String sortDir) {
        this.sortDir = sortDir;
    }
}
