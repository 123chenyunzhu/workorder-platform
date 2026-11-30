package com.workorder.ticket.export;

import com.alibaba.excel.EasyExcel;
import com.workorder.auth.AuthUser;
import com.workorder.ticket.TicketQuery;
import com.workorder.ticket.TicketService;
import com.workorder.ticket.dto.TicketSummary;
import org.springframework.stereotype.Service;

import java.io.OutputStream;
import java.util.List;

@Service
public class TicketExportService {

    /** 单次导出上限，防止一个不加筛选的请求把内存打爆 */
    static final int MAX_ROWS = 50_000;

    private final TicketService ticketService;

    public TicketExportService(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    public void export(AuthUser actor, TicketQuery query, OutputStream outputStream) {
        List<TicketSummary> tickets = ticketService.listForExport(actor, query, MAX_ROWS);
        List<TicketExcelRow> rows = tickets.stream().map(TicketExcelRow::of).toList();
        EasyExcel.write(outputStream, TicketExcelRow.class)
                .sheet("工单")
                .doWrite(rows);
    }
}
