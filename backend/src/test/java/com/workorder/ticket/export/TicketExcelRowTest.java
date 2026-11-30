package com.workorder.ticket.export;

import com.workorder.ticket.dto.TicketSummary;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;

class TicketExcelRowTest {

    private TicketSummary summary(Long assigneeId, String assigneeName) {
        return new TicketSummary(1L, "WO-20261129-0001", "打印机无法连接",
                "PENDING", "待受理", "HIGH", "高", "HARDWARE", "硬件",
                1L, "市场部", 4L, "陈晓", assigneeId, assigneeName,
                LocalDateTime.of(2026, 11, 29, 10, 30), LocalDateTime.of(2026, 11, 29, 11, 0));
    }

    @Test
    @DisplayName("导出行的中文列值来自领域标签，而不是枚举名")
    void mapsLabels() {
        TicketExcelRow row = TicketExcelRow.of(summary(2L, "李工"));

        assertThat(row.getTicketNo()).isEqualTo("WO-20261129-0001");
        assertThat(row.getStatus()).isEqualTo("待受理");
        assertThat(row.getPriority()).isEqualTo("高");
        assertThat(row.getCategory()).isEqualTo("硬件");
        assertThat(row.getAssigneeName()).isEqualTo("李工");
        assertThat(row.getCreatedAt()).isEqualTo("2026-11-29 10:30");
    }

    @Test
    @DisplayName("未指派时处理人列留空，不写 null")
    void emptyAssigneeBecomesBlank() {
        TicketExcelRow row = TicketExcelRow.of(summary(null, null));

        assertThat(row.getAssigneeName()).isEmpty();
    }
}
