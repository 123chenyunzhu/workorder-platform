package com.workorder.ticket;

import com.workorder.auth.AuthUser;
import com.workorder.auth.CurrentUser;
import com.workorder.auth.JwtService;
import com.workorder.auth.Role;
import com.workorder.common.BusinessException;
import com.workorder.common.PageResult;
import com.workorder.ticket.export.TicketExportService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(controllers = TicketController.class)
@AutoConfigureMockMvc(addFilters = false)
class TicketControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private TicketService ticketService;
    @MockitoBean
    private TicketExportService ticketExportService;
    @MockitoBean
    private CurrentUser currentUser;
    /** 过滤器现在要回查账号状态，切片测试里给个空实现即可（addFilters=false 不会真正走到它） */
    @MockitoBean
    private com.workorder.auth.UserMapper userMapper;
    @MockitoBean
    private JwtService jwtService;

    private final AuthUser employee = new AuthUser(4L, "employee1", "陈晓", Role.EMPLOYEE);

    @BeforeEach
    void stubCurrentUser() {
        when(currentUser.require()).thenReturn(employee);
    }

    @Test
    @DisplayName("列表返回统一返回体与分页字段")
    void pageReturnsUnifiedBody() throws Exception {
        when(ticketService.page(any(), any()))
                .thenReturn(new PageResult<>(3, 1, 10, List.of()));

        mockMvc.perform(get("/api/tickets").param("page", "1").param("size", "10"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0))
                .andExpect(jsonPath("$.data.total").value(3))
                .andExpect(jsonPath("$.data.page").value(1))
                .andExpect(jsonPath("$.traceId").exists());
    }

    @Test
    @DisplayName("非法状态参数返回 400 而不是 500")
    void invalidStatusIsBadRequest() throws Exception {
        mockMvc.perform(get("/api/tickets").param("status", "NOT_A_STATUS"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000));
    }

    @Test
    @DisplayName("非法排序字段返回 400，而不是静默回落到默认排序")
    void invalidSortByIsBadRequest() throws Exception {
        mockMvc.perform(get("/api/tickets").param("sortBy", "id; drop table ticket"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000))
                .andExpect(jsonPath("$.message", org.hamcrest.Matchers.containsString("sortBy")));
    }

    @Test
    @DisplayName("页大小越界返回 400")
    void oversizedPageIsBadRequest() throws Exception {
        mockMvc.perform(get("/api/tickets").param("size", "5000"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000));
    }

    @Test
    @DisplayName("工单不存在映射为 404")
    void missingTicketIsNotFound() throws Exception {
        when(ticketService.detail(any(), eq(999L))).thenThrow(BusinessException.notFound("工单"));

        mockMvc.perform(get("/api/tickets/999"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(40400))
                .andExpect(jsonPath("$.message").value("工单不存在"));
    }

    @Test
    @DisplayName("标题为空时返回字段级校验错误")
    void createValidatesTitle() throws Exception {
        String payload = """
                {"title":"  ","description":"描述","priority":"HIGH","category":"HARDWARE","customerId":1}
                """;

        mockMvc.perform(post("/api/tickets").contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(40000))
                .andExpect(jsonPath("$.data.title").exists());
    }

    @Test
    @DisplayName("合法请求体可以建单")
    void createAcceptsValidPayload() throws Exception {
        when(ticketService.submit(any(), any(), any())).thenReturn(null);

        String payload = """
                {"title":"打印机离线","description":"12 楼东侧","priority":"HIGH","category":"HARDWARE","customerId":1}
                """;

        mockMvc.perform(post("/api/tickets").contentType(MediaType.APPLICATION_JSON).content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.code").value(0));
    }

    @Test
    @DisplayName("非法流转返回 409 与 40901")
    void illegalTransitionIsConflict() throws Exception {
        when(ticketService.transition(any(), anyLong(), any()))
                .thenThrow(new BusinessException(com.workorder.common.ErrorCode.INVALID_TRANSITION, "PENDING 不能直接变为 CLOSED"));

        mockMvc.perform(post("/api/tickets/1/transitions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetStatus\":\"CLOSED\"}"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value(40901));
    }

    @Test
    @DisplayName("目标状态不在枚举内返回 400")
    void transitionRejectsUnknownStatus() throws Exception {
        mockMvc.perform(post("/api/tickets/1/transitions")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"targetStatus\":\"DONE\"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.targetStatus").exists());
    }

    @Test
    @DisplayName("空评论被参数校验拦住")
    void commentRequiresNote() throws Exception {
        mockMvc.perform(post("/api/tickets/1/comments")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"note\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.data.note").exists());
    }

    @Test
    @DisplayName("导出响应带 Excel 的 content type 与文件名")
    void exportSetsDownloadHeaders() throws Exception {
        doNothing().when(ticketExportService).export(any(), any(), any());

        mockMvc.perform(get("/api/tickets/export").param("status", "PENDING"))
                .andExpect(status().isOk())
                .andExpect(header().string("Content-Type",
                        "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet"))
                .andExpect(header().string("Content-Disposition",
                        org.hamcrest.Matchers.containsString("attachment; filename*=UTF-8''")));
    }
}


