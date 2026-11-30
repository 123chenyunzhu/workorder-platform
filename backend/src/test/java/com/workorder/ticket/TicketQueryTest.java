package com.workorder.ticket;

import com.baomidou.mybatisplus.core.metadata.OrderItem;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.workorder.common.BusinessException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TicketQueryTest {

    private TicketQuery query(int page, int size, String sortBy, String sortDir) {
        return TicketQuery.of(page, size, null, null, null, null, null, null, null, null, sortBy, sortDir);
    }

    @Test
    @DisplayName("页码与页大小被夹到合法范围")
    void pageIsClamped() {
        Page<Ticket> page = query(0, 500, null, null).toPage();
        assertThat(page.getCurrent()).isEqualTo(1);
        assertThat(page.getSize()).isEqualTo(100);
    }

    @Test
    @DisplayName("排序字段只认白名单，未知字段回落到 created_at")
    void unknownSortFallsBack() {
        Page<Ticket> page = query(1, 10, "id; drop table ticket", "asc").toPage();
        List<OrderItem> orders = page.orders();
        assertThat(orders).isNotEmpty();
        assertThat(orders.get(0).getColumn()).isEqualTo("created_at");
        assertThat(orders.get(0).isAsc()).isTrue();
    }

    @Test
    @DisplayName("白名单内的字段按映射列名排序")
    void whitelistedSortIsMapped() {
        Page<Ticket> page = query(1, 10, "ticketNo", "asc").toPage();
        assertThat(page.orders().get(0).getColumn()).isEqualTo("ticket_no");
    }

    @Test
    @DisplayName("非法枚举值是 400 业务异常，不是 500")
    void invalidEnumIsBadRequest() {
        assertThatThrownBy(() -> TicketQuery.of(1, 10, "NOT_A_STATUS", null, null,
                null, null, null, null, null, null, null))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("status");
    }

    @Test
    @DisplayName("空字符串条件不进入 SQL")
    void blankFiltersAreIgnored() {
        TicketQuery query = TicketQuery.of(1, 10, "", "", "", null, null, "  ", null, null, null, null);
        assertThat(query.status()).isNull();
        assertThat(query.keyword()).isEqualTo("  ");
        assertThat(query.toWrapper(null).getSqlSegment()).doesNotContain("status");
    }
}
