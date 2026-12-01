package com.workorder.ticket;

import com.workorder.auth.AuthUser;
import com.workorder.auth.Role;
import com.workorder.auth.User;
import com.workorder.auth.UserService;
import com.workorder.common.BusinessException;
import com.workorder.common.ErrorCode;
import com.workorder.customer.Customer;
import com.workorder.customer.CustomerService;
import com.workorder.ticket.dto.AssignRequest;
import com.workorder.ticket.dto.CreateTicketRequest;
import com.workorder.ticket.dto.TicketDetail;
import com.workorder.ticket.dto.TransitionRequest;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TicketServiceTest {

    @Mock
    private TicketMapper ticketMapper;
    @Mock
    private TicketActivityMapper activityMapper;
    @Mock
    private CustomerService customerService;
    @Mock
    private UserService userService;

    private TicketService service;

    private final AuthUser employee = new AuthUser(4L, "employee1", "陈晓", Role.EMPLOYEE);
    private final AuthUser agent = new AuthUser(2L, "agent1", "李工", Role.AGENT);
    private final AuthUser admin = new AuthUser(1L, "admin", "管理员", Role.ADMIN);

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Ticket.class);
    }

    @BeforeEach
    void setUp() {
        Clock clock = Clock.fixed(Instant.parse("2026-11-29T10:00:00Z"), ZoneOffset.UTC);
        TicketAccessPolicy policy = new TicketAccessPolicy();
        service = new TicketService(ticketMapper, activityMapper, customerService, userService,
                policy, new TicketPresenter(userService, customerService, policy), clock);
    }

    private Ticket ticket(Long id, TicketStatus status, Long requesterId, Long assigneeId) {
        Ticket ticket = new Ticket();
        ticket.setId(id);
        ticket.setTicketNo("WO-20261129-" + String.format("%04d", id));
        ticket.setTitle("打印机无法连接");
        ticket.setDescription("12 楼打印机离线");
        ticket.setStatus(status);
        ticket.setPriority(TicketPriority.HIGH);
        ticket.setCategory(TicketCategory.HARDWARE);
        ticket.setCustomerId(1L);
        ticket.setRequesterId(requesterId);
        ticket.setAssigneeId(assigneeId);
        ticket.setVersion(0);
        ticket.setCreatedAt(LocalDateTime.now());
        ticket.setUpdatedAt(LocalDateTime.now());
        return ticket;
    }

    private void stubDetailLookups() {
        lenient().when(activityMapper.selectList(any())).thenReturn(List.of());
        lenient().when(userService.displayNames(any())).thenReturn(java.util.Map.of());
        lenient().when(customerService.names(any())).thenReturn(java.util.Map.of(1L, "市场部"));
    }

    @Test
    @DisplayName("提交工单：落 PENDING、回填单号、写 CREATED 时间线")
    void submitCreatesPendingTicket() {
        Customer customer = new Customer();
        customer.setId(1L);
        customer.setEnabled(true);
        when(customerService.requireActive(1L)).thenReturn(customer);
        doAnswer(invocation -> {
            Ticket entity = invocation.getArgument(0);
            entity.setId(100L);
            return 1;
        }).when(ticketMapper).insert(any(Ticket.class));

        Ticket persisted = ticket(100L, TicketStatus.PENDING, 4L, null);
        when(ticketMapper.selectById(100L)).thenReturn(persisted);
        stubDetailLookups();

        TicketDetail detail = service.submit(employee,
                new CreateTicketRequest("打印机无法连接", "12 楼打印机离线", "HIGH", "HARDWARE", 1L), null);

        assertThat(detail.summary().status()).isEqualTo("PENDING");
        assertThat(detail.summary().ticketNo()).isEqualTo("WO-20261129-0100");
        assertThat(detail.summary().requesterId()).isEqualTo(4L);
        verify(ticketMapper).update(isNull(), any());
        verify(activityMapper).insert(org.mockito.ArgumentMatchers.<TicketActivity>argThat(
                activity -> activity.getType() == ActivityType.CREATED));
    }

    @Test
    @DisplayName("提交工单：单号用完整自增 id，跨 1 万后不与其他单撞号")
    void submitKeepsTicketNoUniqueBeyondTenThousand() {
        Customer customer = new Customer();
        customer.setId(1L);
        customer.setEnabled(true);
        when(customerService.requireActive(1L)).thenReturn(customer);
        doAnswer(invocation -> {
            Ticket entity = invocation.getArgument(0);
            entity.setId(10265L);
            return 1;
        }).when(ticketMapper).insert(any(Ticket.class));

        Ticket persisted = ticket(10265L, TicketStatus.PENDING, 4L, null);
        when(ticketMapper.selectById(10265L)).thenReturn(persisted);
        stubDetailLookups();

        TicketDetail detail = service.submit(employee,
                new CreateTicketRequest("打印机无法连接", "12 楼打印机离线", "HIGH", "HARDWARE", 1L), null);

        // 老实现取 id % 10000，10265 会变成 0265，与 id=265 的单号重复，撞 uk_ticket_no 直接 500
        assertThat(detail.summary().ticketNo()).isEqualTo("WO-20261129-10265");
    }

    @Test
    @DisplayName("处理人认领：PENDING → IN_PROGRESS 且指派给自己")
    void agentClaimsTicket() {
        Ticket ticket = ticket(5L, TicketStatus.PENDING, 5L, null);
        when(ticketMapper.selectById(5L)).thenReturn(ticket);
        when(userService.requireAssignable(2L)).thenReturn(user(2L, "李工"));
        when(ticketMapper.updateById(any(Ticket.class))).thenReturn(1);
        stubDetailLookups();

        service.assign(agent, 5L, new AssignRequest(null, null));

        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.IN_PROGRESS);
        assertThat(ticket.getAssigneeId()).isEqualTo(2L);
        verify(activityMapper).insert(org.mockito.ArgumentMatchers.<TicketActivity>argThat(
                activity -> activity.getType() == ActivityType.ASSIGNED));
    }

    @Test
    @DisplayName("报单人不能指派工单")
    void employeeCannotAssign() {
        Ticket ticket = ticket(5L, TicketStatus.PENDING, 4L, null);
        when(ticketMapper.selectById(5L)).thenReturn(ticket);

        assertThatThrownBy(() -> service.assign(employee, 5L, new AssignRequest(2L, null)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).errorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
        verify(ticketMapper, never()).updateById(any(Ticket.class));
    }

    @Test
    @DisplayName("处理人不能把别人的单改派给自己")
    void agentCannotStealTicket() {
        Ticket ticket = ticket(5L, TicketStatus.IN_PROGRESS, 5L, 3L);
        when(ticketMapper.selectById(5L)).thenReturn(ticket);

        assertThatThrownBy(() -> service.assign(agent, 5L, new AssignRequest(null, null)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).errorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
    }

    @Test
    @DisplayName("提交结论为空时必须 422，不能把空结论写进 RESOLVED")
    void resolveRequiresResolution() {
        Ticket ticket = ticket(6L, TicketStatus.IN_PROGRESS, 5L, 2L);
        when(ticketMapper.selectById(6L)).thenReturn(ticket);

        assertThatThrownBy(() -> service.transition(agent, 6L, new TransitionRequest("RESOLVED", "  ", null)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).errorCode())
                .isEqualTo(ErrorCode.BUSINESS_RULE_VIOLATION);
        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.IN_PROGRESS);
    }

    @Test
    @DisplayName("驳回必须写原因")
    void rejectRequiresNote() {
        Ticket ticket = ticket(7L, TicketStatus.RESOLVED, 4L, 2L);
        when(ticketMapper.selectById(7L)).thenReturn(ticket);

        assertThatThrownBy(() -> service.transition(employee, 7L, new TransitionRequest("IN_PROGRESS", null, " ")))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).errorCode())
                .isEqualTo(ErrorCode.BUSINESS_RULE_VIOLATION);
    }

    @Test
    @DisplayName("并发流转时乐观锁失败返回 409")
    void optimisticLockConflict() {
        Ticket ticket = ticket(8L, TicketStatus.IN_PROGRESS, 5L, 2L);
        when(ticketMapper.selectById(8L)).thenReturn(ticket);
        when(ticketMapper.updateById(any(Ticket.class))).thenReturn(0);

        assertThatThrownBy(() -> service.transition(agent, 8L,
                new TransitionRequest("RESOLVED", "已更换网线", null)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).errorCode())
                .isEqualTo(ErrorCode.CONFLICT);
    }

    @Test
    @DisplayName("表里不存在的边直接 409，并且不落库")
    void illegalTransitionIsRejected() {
        Ticket ticket = ticket(9L, TicketStatus.PENDING, 5L, null);
        when(ticketMapper.selectById(9L)).thenReturn(ticket);

        assertThatThrownBy(() -> service.transition(admin, 9L, new TransitionRequest("CLOSED", null, null)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).errorCode())
                .isEqualTo(ErrorCode.INVALID_TRANSITION);
        verify(ticketMapper, never()).updateById(any(Ticket.class));
    }

    @Test
    @DisplayName("报单人看不到别人的工单")
    void employeeCannotSeeOthersTicket() {
        Ticket ticket = ticket(10L, TicketStatus.PENDING, 5L, null);
        when(ticketMapper.selectById(10L)).thenReturn(ticket);

        assertThatThrownBy(() -> service.detail(employee, 10L))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).errorCode())
                .isEqualTo(ErrorCode.FORBIDDEN);
    }

    @Test
    @DisplayName("验收关闭会写 closedAt 并追加时间线")
    void confirmSetsClosedAt() {
        Ticket ticket = ticket(11L, TicketStatus.RESOLVED, 4L, 2L);
        ticket.setResolution("已处理");
        when(ticketMapper.selectById(11L)).thenReturn(ticket);
        when(ticketMapper.updateById(any(Ticket.class))).thenReturn(1);
        stubDetailLookups();

        service.transition(employee, 11L, new TransitionRequest("CLOSED", null, "验收通过"));

        assertThat(ticket.getStatus()).isEqualTo(TicketStatus.CLOSED);
        assertThat(ticket.getClosedAt()).isNotNull();
    }

    private User user(Long id, String name) {
        User user = new User();
        user.setId(id);
        user.setDisplayName(name);
        user.setRole(Role.AGENT);
        user.setEnabled(true);
        return user;
    }
}


