package com.workorder.ticket;

import com.workorder.auth.AuthUser;
import com.workorder.auth.CurrentUser;
import com.workorder.common.ApiResponse;
import com.workorder.common.PageResult;
import com.workorder.ticket.dto.AssignRequest;
import com.workorder.ticket.dto.CommentRequest;
import com.workorder.ticket.dto.CreateTicketRequest;
import com.workorder.ticket.dto.TicketDetail;
import com.workorder.ticket.dto.TicketSummary;
import com.workorder.ticket.dto.TransitionRequest;
import com.workorder.ticket.export.TicketExportService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.io.IOException;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.time.LocalDateTime;

@Tag(name = "工单")
@RestController
@RequestMapping("/api/tickets")
public class TicketController {

    private final TicketService ticketService;
    private final TicketExportService ticketExportService;
    private final CurrentUser currentUser;

    public TicketController(TicketService ticketService,
                            TicketExportService ticketExportService,
                            CurrentUser currentUser) {
        this.ticketService = ticketService;
        this.ticketExportService = ticketExportService;
        this.currentUser = currentUser;
    }

    @Operation(summary = "分页条件查询")
    @GetMapping
    public ApiResponse<PageResult<TicketSummary>> page(
            @RequestParam(defaultValue = "1") int page,
            @RequestParam(defaultValue = "10") int size,
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String priority,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) Long assigneeId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime createdFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime createdTo,
            @RequestParam(required = false) String sortBy,
            @RequestParam(required = false) String sortDir) {
        TicketQuery query = TicketQuery.of(page, size, status, priority, category, customerId, assigneeId,
                keyword, createdFrom, createdTo, sortBy, sortDir);
        return ApiResponse.ok(ticketService.page(currentUser.require(), query));
    }

    @Operation(summary = "工单详情（含时间线与可执行动作）")
    @GetMapping("/{id}")
    public ApiResponse<TicketDetail> detail(@PathVariable Long id) {
        return ApiResponse.ok(ticketService.detail(currentUser.require(), id));
    }

    @Operation(summary = "提交工单")
    @PostMapping
    public ApiResponse<TicketDetail> create(@Valid @RequestBody CreateTicketRequest request) {
        return ApiResponse.ok(ticketService.submit(currentUser.require(), request));
    }

    @Operation(summary = "指派 / 认领")
    @PostMapping("/{id}/assign")
    public ApiResponse<TicketDetail> assign(@PathVariable Long id, @Valid @RequestBody AssignRequest request) {
        return ApiResponse.ok(ticketService.assign(currentUser.require(), id, request));
    }

    @Operation(summary = "状态流转")
    @PostMapping("/{id}/transitions")
    public ApiResponse<TicketDetail> transition(@PathVariable Long id, @Valid @RequestBody TransitionRequest request) {
        return ApiResponse.ok(ticketService.transition(currentUser.require(), id, request));
    }

    @Operation(summary = "追加评论")
    @PostMapping("/{id}/comments")
    public ApiResponse<TicketDetail> comment(@PathVariable Long id, @Valid @RequestBody CommentRequest request) {
        return ApiResponse.ok(ticketService.comment(currentUser.require(), id, request.note()));
    }

    @Operation(summary = "按当前筛选条件导出 Excel")
    @GetMapping("/export")
    public void export(
            @RequestParam(required = false) String status,
            @RequestParam(required = false) String priority,
            @RequestParam(required = false) String category,
            @RequestParam(required = false) Long customerId,
            @RequestParam(required = false) Long assigneeId,
            @RequestParam(required = false) String keyword,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime createdFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE_TIME) LocalDateTime createdTo,
            @RequestParam(required = false) String sortBy,
            @RequestParam(required = false) String sortDir,
            HttpServletResponse response) throws IOException {
        AuthUser actor = currentUser.require();
        TicketQuery query = TicketQuery.of(1, 1, status, priority, category, customerId, assigneeId,
                keyword, createdFrom, createdTo, sortBy, sortDir);
        String filename = URLEncoder.encode("工单导出-" + LocalDate.now() + ".xlsx", StandardCharsets.UTF_8)
                .replace("+", "%20");
        // 不要在这里 setCharacterEncoding：它会把 charset 拼进 Content-Type，下载器据此判断类型会出问题
        response.setContentType("application/vnd.openxmlformats-officedocument.spreadsheetml.sheet");
        response.setHeader("Content-Disposition", "attachment; filename*=UTF-8''" + filename);
        ticketExportService.export(actor, query, response.getOutputStream());
    }
}
