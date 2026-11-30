package com.workorder.ticket;

import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.OrderItem;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import com.workorder.common.BusinessException;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class TicketFilterTest {

    /** LambdaQueryWrapper 解析列名要靠 TableInfo，纯单元测试里没有 MyBatis 启动流程，手动初始化一次 */
    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Ticket.class);
    }

    private TicketFilter filter(Integer page, Integer size, String sortBy, String sortDir) {
        TicketFilter filter = new TicketFilter();
        filter.setPage(page);
        filter.setSize(size);
        filter.setSortBy(sortBy);
        filter.setSortDir(sortDir);
        return filter;
    }

    @Test
    @DisplayName("缺省是第 1 页、每页 10 条、按创建时间倒序")
    void defaultsArePageOneSizeTenNewestFirst() {
        Page<Ticket> page = new TicketFilter().toPage();
        assertThat(page.getCurrent()).isEqualTo(1);
        assertThat(page.getSize()).isEqualTo(10);
        List<OrderItem> orders = page.orders();
        assertThat(orders.get(0).getColumn()).isEqualTo("created_at");
        assertThat(orders.get(0).isAsc()).isFalse();
        assertThat(orders.get(1).getColumn()).isEqualTo("id");
    }

    @Test
    @DisplayName("page 小于 1 直接 400，不再静默纠正")
    void pageBelowOneIsRejected() {
        assertThatThrownBy(() -> filter(0, 10, null, null).validated())
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("page");
    }

    @Test
    @DisplayName("size 越界直接 400")
    void sizeOutOfRangeIsRejected() {
        assertThatThrownBy(() -> filter(1, 0, null, null).validated())
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("size");
        assertThatThrownBy(() -> filter(1, TicketFilter.MAX_PAGE_SIZE + 1, null, null).validated())
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("size");
    }

    @Test
    @DisplayName("size 上限本身是合法的")
    void sizeAtUpperBoundPasses() {
        assertThat(filter(1, TicketFilter.MAX_PAGE_SIZE, null, null).toPage().getSize())
                .isEqualTo(TicketFilter.MAX_PAGE_SIZE);
    }

    @Test
    @DisplayName("非法枚举值是 400 业务异常，不是 500")
    void invalidEnumIsBadRequest() {
        TicketFilter filter = new TicketFilter();
        filter.setStatus("NOT_A_STATUS");
        assertThatThrownBy(filter::validated)
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("status");
    }

    @Test
    @DisplayName("优先级与分类的非法取值同样被拒")
    void invalidPriorityAndCategoryAreRejected() {
        TicketFilter priority = new TicketFilter();
        priority.setPriority("SOMEDAY");
        assertThatThrownBy(priority::validated).hasMessageContaining("priority");

        TicketFilter category = new TicketFilter();
        category.setCategory("KITCHEN");
        assertThatThrownBy(category::validated).hasMessageContaining("category");
    }

    @Test
    @DisplayName("排序字段只认白名单，白名单外是 400")
    void unknownSortIsRejected() {
        assertThatThrownBy(() -> filter(1, 10, "id; drop table ticket", "asc").validated())
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("sortBy");
    }

    @Test
    @DisplayName("白名单内的字段按映射列名排序")
    void whitelistedSortIsMapped() {
        Page<Ticket> page = filter(1, 10, "ticketNo", "asc").toPage();
        assertThat(page.orders().get(0).getColumn()).isEqualTo("ticket_no");
        assertThat(page.orders().get(0).isAsc()).isTrue();
    }

    @Test
    @DisplayName("排序方向只接受 asc/desc")
    void unknownSortDirIsRejected() {
        assertThatThrownBy(() -> filter(1, 10, "createdAt", "sideways").validated())
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("sortDir");
    }

    @Test
    @DisplayName("空白字符串条件不进入 SQL")
    void blankFiltersAreIgnored() {
        TicketFilter filter = new TicketFilter();
        filter.setStatus("  ");
        filter.setPriority("");
        filter.setCategory(" ");
        filter.setKeyword("   ");

        assertThat(filter.toWrapper(null).getSqlSegment()).doesNotContain("status");
    }

    @Test
    @DisplayName("关键词去掉首尾空白后落成模糊匹配")
    void keywordIsTrimmedAndApplied() {
        TicketFilter filter = new TicketFilter();
        filter.setKeyword("  打印机  ");

        String sql = filter.toWrapper(null).getSqlSegment();
        assertThat(sql).contains("title");
        assertThat(sql).contains("ticket_no");
        assertThat(sql).doesNotContain("打印机").as("关键词必须走参数绑定，不能拼进 SQL");
    }

    @Test
    @DisplayName("数据边界作为显式参数进入 WHERE，而不是可忘记的约定")
    void requesterScopeBecomesPredicate() {
        String scoped = new TicketFilter().toWrapper(4L).getSqlSegment();
        String unscoped = new TicketFilter().toWrapper(null).getSqlSegment();
        assertThat(scoped).contains("requester_id");
        assertThat(unscoped).doesNotContain("requester_id");
    }

    @Test
    @DisplayName("导出口丢掉分页，但保留筛选与排序")
    void forExportDropsPagination() {
        TicketFilter filter = filter(7, 50, "updatedAt", "asc");
        filter.setStatus("PENDING");

        TicketFilter export = filter.forExport();
        Page<Ticket> page = export.toExportPage();

        assertThat(page.getCurrent()).isEqualTo(1);
        assertThat(page.getSize()).isEqualTo(TicketFilter.MAX_EXPORT_ROWS);
        assertThat(page.orders().get(0).getColumn()).isEqualTo("updated_at");
        assertThat(export.toWrapper(null).getSqlSegment()).contains("status");
    }

    @Test
    @DisplayName("时间区间两端都进入 WHERE")
    void createdAtRangeBecomesPredicate() {
        TicketFilter filter = new TicketFilter();
        filter.setCreatedFrom(LocalDateTime.of(2026, 11, 1, 0, 0));
        filter.setCreatedTo(LocalDateTime.of(2026, 11, 30, 23, 59));

        String sql = filter.toWrapper(null).getSqlSegment();
        assertThat(sql).contains("created_at >= ");
        assertThat(sql).contains("created_at <= ");
    }

    @Test
    @DisplayName("validated 幂等，重复调用不会重复解析")
    void validatedIsIdempotent() {
        TicketFilter filter = filter(2, 20, "createdAt", "desc");
        assertThat(filter.validated().toPage().getSize()).isEqualTo(20);
        assertThat(filter.validated().toPage().getCurrent()).isEqualTo(2);
    }
}
