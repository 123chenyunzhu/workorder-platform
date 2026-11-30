package com.workorder.ticket.export;

import com.alibaba.excel.EasyExcel;
import com.workorder.auth.AuthUser;
import com.workorder.auth.Role;
import com.workorder.ticket.TicketQuery;
import com.workorder.ticket.TicketService;
import com.workorder.ticket.dto.TicketSummary;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TicketExportServiceTest {

    @Mock
    private TicketService ticketService;

    private final AuthUser employee = new AuthUser(4L, "employee1", "陈晓", Role.EMPLOYEE);

    private TicketSummary summary(long id, String no, String title) {
        return new TicketSummary(id, no, title, "PENDING", "待受理", "MEDIUM", "中", "SOFTWARE", "软件",
                1L, "市场部", 4L, "陈晓", null, null,
                LocalDateTime.of(2026, 11, 29, 9, 0), LocalDateTime.of(2026, 11, 29, 9, 0));
    }

    @Test
    @DisplayName("导出文件能被读回，行数与筛选结果一致")
    void exportWritesEveryRow() {
        when(ticketService.listForExport(any(), any(), anyInt()))
                .thenReturn(List.of(summary(1L, "WO-0001", "打印机"), summary(2L, "WO-0002", "VPN")));

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        new TicketExportService(ticketService).export(employee, emptyQuery(), out);

        List<Map<Integer, String>> rows = EasyExcel.read(new ByteArrayInputStream(out.toByteArray()))
                .sheet().doReadSync();
        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).get(0)).isEqualTo("WO-0001");
        assertThat(rows.get(1).get(1)).isEqualTo("VPN");
    }

    @Test
    @DisplayName("空结果也生成合法工作簿，不抛异常")
    void exportHandlesEmptyResult() {
        when(ticketService.listForExport(any(), any(), anyInt())).thenReturn(List.of());

        ByteArrayOutputStream out = new ByteArrayOutputStream();
        new TicketExportService(ticketService).export(employee, emptyQuery(), out);

        assertThat(out.size()).isGreaterThan(0);
        List<Map<Integer, String>> rows = EasyExcel.read(new ByteArrayInputStream(out.toByteArray()))
                .sheet().doReadSync();
        assertThat(rows).isEmpty();
    }

    private TicketQuery emptyQuery() {
        return TicketQuery.of(1, 10, null, null, null, null, null, null, null, null, null, null);
    }
}
