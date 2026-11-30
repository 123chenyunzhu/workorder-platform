package com.workorder.ticket.export;

import com.alibaba.excel.annotation.ExcelProperty;
import com.alibaba.excel.annotation.write.style.ColumnWidth;
import com.workorder.ticket.dto.TicketSummary;

import java.time.format.DateTimeFormatter;

/**
 * Excel 的一行。列顺序就是文件里的列顺序，改动会破坏别人已经写好的对接脚本，慎改。
 */
public class TicketExcelRow {

    private static final DateTimeFormatter TIME = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm");

    @ExcelProperty("单号")
    @ColumnWidth(18)
    private String ticketNo;

    @ExcelProperty("标题")
    @ColumnWidth(40)
    private String title;

    @ExcelProperty("状态")
    @ColumnWidth(10)
    private String status;

    @ExcelProperty("优先级")
    @ColumnWidth(10)
    private String priority;

    @ExcelProperty("分类")
    @ColumnWidth(10)
    private String category;

    @ExcelProperty("客户")
    @ColumnWidth(20)
    private String customerName;

    @ExcelProperty("报单人")
    @ColumnWidth(12)
    private String requesterName;

    @ExcelProperty("处理人")
    @ColumnWidth(12)
    private String assigneeName;

    @ExcelProperty("创建时间")
    @ColumnWidth(18)
    private String createdAt;

    @ExcelProperty("更新时间")
    @ColumnWidth(18)
    private String updatedAt;

    public static TicketExcelRow of(TicketSummary summary) {
        TicketExcelRow row = new TicketExcelRow();
        row.ticketNo = summary.ticketNo();
        row.title = summary.title();
        row.status = summary.statusLabel();
        row.priority = summary.priorityLabel();
        row.category = summary.categoryLabel();
        row.customerName = summary.customerName();
        row.requesterName = summary.requesterName();
        row.assigneeName = summary.assigneeName() == null ? "" : summary.assigneeName();
        row.createdAt = summary.createdAt() == null ? "" : summary.createdAt().format(TIME);
        row.updatedAt = summary.updatedAt() == null ? "" : summary.updatedAt().format(TIME);
        return row;
    }

    public String getTicketNo() {
        return ticketNo;
    }

    public String getTitle() {
        return title;
    }

    public String getStatus() {
        return status;
    }

    public String getPriority() {
        return priority;
    }

    public String getCategory() {
        return category;
    }

    public String getCustomerName() {
        return customerName;
    }

    public String getRequesterName() {
        return requesterName;
    }

    public String getAssigneeName() {
        return assigneeName;
    }

    public String getCreatedAt() {
        return createdAt;
    }

    public String getUpdatedAt() {
        return updatedAt;
    }
}
