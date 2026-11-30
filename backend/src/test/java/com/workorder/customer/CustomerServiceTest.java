package com.workorder.customer;

import com.baomidou.mybatisplus.core.conditions.Wrapper;
import com.workorder.common.BusinessException;
import com.workorder.common.ErrorCode;
import com.workorder.customer.dto.CustomerRequest;
import com.baomidou.mybatisplus.core.MybatisConfiguration;
import com.baomidou.mybatisplus.core.metadata.TableInfoHelper;
import org.apache.ibatis.builder.MapperBuilderAssistant;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class CustomerServiceTest {

    @Mock
    private CustomerMapper customerMapper;

    @InjectMocks
    private CustomerService customerService;

    @BeforeAll
    static void initTableInfo() {
        TableInfoHelper.initTableInfo(new MapperBuilderAssistant(new MybatisConfiguration(), ""), Customer.class);
    }

    @Test
    @DisplayName("重名客户不允许创建")
    void duplicateNameRejected() {
        when(customerMapper.selectCount(any(Wrapper.class))).thenReturn(1L);

        assertThatThrownBy(() -> customerService.create(new CustomerRequest("市场部", null, null, null, true)))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).errorCode())
                .isEqualTo(ErrorCode.BUSINESS_RULE_VIOLATION);
        verify(customerMapper, never()).insert(any(Customer.class));
    }

    @Test
    @DisplayName("创建时名称去空格并默认启用")
    void createTrimsName() {
        when(customerMapper.selectCount(any(Wrapper.class))).thenReturn(0L);

        customerService.create(new CustomerRequest("  财务部  ", "周倩", "020-8888 1002", "备注", null));

        ArgumentCaptor<Customer> captor = ArgumentCaptor.forClass(Customer.class);
        verify(customerMapper).insert(captor.capture());
        assertThat(captor.getValue().getName()).isEqualTo("财务部");
        assertThat(captor.getValue().getEnabled()).isTrue();
        assertThat(captor.getValue().getDeleted()).isFalse();
    }

    @Test
    @DisplayName("停用的客户不能用来建单")
    void disabledCustomerCannotBeUsed() {
        Customer disabled = new Customer();
        disabled.setId(9L);
        disabled.setEnabled(false);
        when(customerMapper.selectById(9L)).thenReturn(disabled);

        assertThatThrownBy(() -> customerService.requireActive(9L))
                .isInstanceOf(BusinessException.class)
                .hasMessageContaining("停用");
    }

    @Test
    @DisplayName("客户不存在时返回 404 语义的异常")
    void missingCustomerIsNotFound() {
        when(customerMapper.selectById(404L)).thenReturn(null);

        assertThatThrownBy(() -> customerService.requireActive(404L))
                .isInstanceOf(BusinessException.class)
                .extracting(ex -> ((BusinessException) ex).errorCode())
                .isEqualTo(ErrorCode.NOT_FOUND);
    }
}


