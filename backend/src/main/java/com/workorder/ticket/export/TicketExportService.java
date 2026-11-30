package com.workorder.ticket.export;

import com.alibaba.excel.EasyExcel;
import com.workorder.auth.AuthUser;
import com.workorder.ticket.TicketFilter;
import com.workorder.ticket.TicketService;
import com.workorder.ticket.dto.TicketSummary;
import org.springframework.stereotype.Service;

import java.io.OutputStream;
import java.util.List;

@Service
public class TicketExportService {

    private final TicketService ticketService;

    public TicketExportService(TicketService ticketService) {
        this.ticketService = ticketService;
    }

    /**
     * 筛条件、数据边界、行数上限都在 {@link TicketService#listForExport} 里，这里只负责写文件。
     */
    public void export(AuthUser actor, TicketFilter filter, OutputStream outputStream) {
        List<TicketSummary> tickets = ticketService.listForExport(actor, filter);
        List<TicketExcelRow> rows = tickets.stream().map(TicketExcelRow::of).toList();
        EasyExcel.write(outputStream, TicketExcelRow.class)
                .sheet("工单")
                .doWrite(rows);
    }
}
