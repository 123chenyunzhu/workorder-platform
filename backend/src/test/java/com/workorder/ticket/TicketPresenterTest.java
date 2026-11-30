package com.workorder.ticket;

import com.workorder.auth.AuthUser;
import com.workorder.auth.Role;
import com.workorder.auth.UserService;
import com.workorder.customer.CustomerService;
import com.workorder.ticket.dto.ActivityView;
import com.workorder.ticket.dto.TicketDetail;
import com.workorder.ticket.dto.TicketSummary;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyCollection;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TicketPresenterTest {

    @Mock
    private UserService userService;
    @Mock
    private CustomerService customerService;

    private TicketPresenter presenter;

    private final AuthUser admin = new AuthUser(1L, "admin", "管理员", Role.ADMIN);
    private final AuthUser employee = new AuthUser(4L, "employee1", "陈晓", Role.EMPLOYEE);

    @BeforeEach
    void setUp() {
        presenter = new TicketPresenter(userService, customerService, new TicketAccessPolicy());
    }

    private Ticket ticket(long id, TicketStatus status, long requesterId, Long assigneeId, long customerId) {
        Ticket ticket = new Ticket();
        ticket.setId(id);
        ticket.setTicketNo("WO-20261130-" + String.format("%04d", id));
        ticket.setTitle("打印机离线");
        ticket.setDescription("12 楼东侧");
        ticket.setStatus(status);
        ticket.setPriority(TicketPriority.HIGH);
        ticket.setCategory(TicketCategory.HARDWARE);
        ticket.setCustomerId(customerId);
        ticket.setRequesterId(requesterId);
        ticket.setAssigneeId(assigneeId);
        ticket.setVersion(3);
        ticket.setCreatedAt(LocalDateTime.of(2026, 11, 30, 9, 0));
        ticket.setUpdatedAt(LocalDateTime.of(2026, 11, 30, 10, 0));
        return ticket;
    }

    private TicketActivity activity(long id, ActivityType type, long operatorId) {
        TicketActivity activity = new TicketActivity();
        activity.setId(id);
        activity.setTicketId(1L);
        activity.setType(type);
        activity.setFromStatus(TicketStatus.PENDING);
        activity.setToStatus(TicketStatus.IN_PROGRESS);
        activity.setOperatorId(operatorId);
        activity.setNote("认领");
        activity.setCreatedAt(LocalDateTime.of(2026, 11, 30, 9, 30));
        return activity;
    }

    @Test
    @DisplayName("列表批量取名：一次查客户、一次查人，人名按 id 补齐")
    void summarisesTicketsWithOneLookupEach() {
        when(customerService.names(anyCollection())).thenReturn(Map.of(1L, "市场部", 2L, "财务部"));
        when(userService.displayNames(anyCollection())).thenReturn(Map.of(4L, "陈晓", 2L, "李工"));

        List<TicketSummary> rows = presenter.summaries(List.of(
                ticket(1L, TicketStatus.IN_PROGRESS, 4L, 2L, 1L),
                ticket(2L, TicketStatus.PENDING, 5L, null, 2L)));

        assertThat(rows).hasSize(2);
        assertThat(rows.get(0).customerName()).isEqualTo("市场部");
        assertThat(rows.get(0).requesterName()).isEqualTo("陈晓");
        assertThat(rows.get(0).assigneeName()).isEqualTo("李工");
        assertThat(rows.get(0).statusLabel()).isEqualTo("处理中");
        assertThat(rows.get(1).assigneeId()).isNull();
        assertThat(rows.get(1).assigneeName()).isNull();
        assertThat(rows.get(1).customerName()).isEqualTo("财务部");

        ArgumentCaptor<Collection<Long>> userIds = ArgumentCaptor.forClass(Collection.class);
        verify(userService).displayNames(userIds.capture());
        assertThat(userIds.getValue()).containsExactlyInAnyOrder(4L, 5L, 2L);
    }

    @Test
    @DisplayName("空列表不触发任何取名查询")
    void emptyListSkipsLookups() {
        assertThat(presenter.summaries(List.of())).isEmpty();
        verify(userService, never()).displayNames(any());
        verify(customerService, never()).names(any());
    }

    @Test
    @DisplayName("详情：时间线里的操作人也要有名字，正文与版本原样透出")
    void detailCarriesTimelineNamesAndContent() {
        when(userService.displayNames(anyCollection())).thenReturn(Map.of(4L, "陈晓", 2L, "李工", 3L, "赵工"));
        when(customerService.names(anyCollection())).thenReturn(Map.of(1L, "市场部"));

        TicketDetail detail = presenter.detail(admin,
                ticket(1L, TicketStatus.IN_PROGRESS, 4L, 2L, 1L),
                List.of(activity(7L, ActivityType.CREATED, 4L), activity(8L, ActivityType.ASSIGNED, 3L)));

        assertThat(detail.summary().customerName()).isEqualTo("市场部");
        assertThat(detail.summary().assigneeName()).isEqualTo("李工");
        assertThat(detail.description()).isEqualTo("12 楼东侧");
        assertThat(detail.version()).isEqualTo(3);
        assertThat(detail.activities()).extracting(ActivityView::operatorName)
                .containsExactly("陈晓", "赵工");
        assertThat(detail.activities().get(0).typeLabel()).isEqualTo("创建");
    }

    @Test
    @DisplayName("详情：可执行动作由访问策略算，管理员比报单人多")
    void detailActionsFollowAccessPolicy() {
        when(userService.displayNames(anyCollection())).thenReturn(Map.of(4L, "陈晓"));
        when(customerService.names(anyCollection())).thenReturn(Map.of(1L, "市场部"));

        Ticket pending = ticket(1L, TicketStatus.PENDING, 4L, null, 1L);
        TicketDetail asAdmin = presenter.detail(admin, pending, List.of());
        TicketDetail asEmployee = presenter.detail(employee, pending, List.of());

        assertThat(asAdmin.allowedActions()).containsExactlyInAnyOrder("IN_PROGRESS", "CANCELLED");
        assertThat(asEmployee.allowedActions()).containsExactly("CANCELLED");
    }

    @Test
    @DisplayName("详情：没有处理人时不查多余的人名，也不报错")
    void detailWithoutAssignee() {
        when(userService.displayNames(anyCollection())).thenReturn(Map.of(4L, "陈晓"));
        when(customerService.names(anyCollection())).thenReturn(Map.of(1L, "市场部"));

        TicketDetail detail = presenter.detail(employee, ticket(1L, TicketStatus.PENDING, 4L, null, 1L), List.of());

        assertThat(detail.summary().assigneeName()).isNull();
        assertThat(detail.activities()).isEmpty();
    }
}
