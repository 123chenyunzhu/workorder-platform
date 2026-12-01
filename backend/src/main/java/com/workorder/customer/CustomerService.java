package com.workorder.customer;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.workorder.common.BusinessException;
import com.workorder.common.ErrorCode;
import com.workorder.common.LikePattern;
import com.workorder.customer.dto.CustomerRequest;
import com.workorder.customer.dto.CustomerView;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class CustomerService {

    private final CustomerMapper customerMapper;

    public CustomerService(CustomerMapper customerMapper) {
        this.customerMapper = customerMapper;
    }

    public List<CustomerView> list(String keyword, Boolean enabled) {
        LambdaQueryWrapper<Customer> query = Wrappers.<Customer>lambdaQuery()
                .eq(enabled != null, Customer::getEnabled, enabled)
                .orderByAsc(Customer::getId);
        if (StringUtils.hasText(keyword)) {
            String pattern = LikePattern.literal(keyword.trim());
            query.and(w -> w.like(Customer::getName, pattern).or().like(Customer::getContactName, pattern));
        }
        return customerMapper.selectList(query).stream().map(CustomerView::from).toList();
    }

    @Transactional
    public CustomerView create(CustomerRequest request) {
        requireNameUnique(request.name(), null);
        LocalDateTime now = LocalDateTime.now();
        Customer customer = new Customer();
        customer.setName(request.name().trim());
        customer.setContactName(request.contactName());
        customer.setContactPhone(request.contactPhone());
        customer.setRemark(request.remark());
        customer.setEnabled(request.enabled() == null || request.enabled());
        customer.setDeleted(false);
        customer.setCreatedAt(now);
        customer.setUpdatedAt(now);
        customerMapper.insert(customer);
        return CustomerView.from(customer);
    }

    @Transactional
    public CustomerView update(Long id, CustomerRequest request) {
        Customer customer = customerMapper.selectById(id);
        if (customer == null) {
            throw BusinessException.notFound("客户");
        }
        requireNameUnique(request.name(), id);
        customer.setName(request.name().trim());
        customer.setContactName(request.contactName());
        customer.setContactPhone(request.contactPhone());
        customer.setRemark(request.remark());
        if (request.enabled() != null) {
            customer.setEnabled(request.enabled());
        }
        customer.setUpdatedAt(LocalDateTime.now());
        customerMapper.updateById(customer);
        return CustomerView.from(customer);
    }

    /**
     * 建单时唯一需要知道的客户事实：这个客户存在且可用。
     */
    public Customer requireActive(Long customerId) {
        Customer customer = customerMapper.selectById(customerId);
        if (customer == null) {
            throw BusinessException.notFound("客户");
        }
        if (!Boolean.TRUE.equals(customer.getEnabled())) {
            throw new BusinessException(ErrorCode.BUSINESS_RULE_VIOLATION, "客户已停用，不能新建工单");
        }
        return customer;
    }

    /**
     * 批量取客户名，供工单列表/导出回填。一次查询，不在循环里查库。
     */
    public Map<Long, String> names(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        return customerMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(Customer::getId, Customer::getName));
    }

    private void requireNameUnique(String name, Long excludeId) {
        Long count = customerMapper.selectCount(Wrappers.<Customer>lambdaQuery()
                .eq(Customer::getName, name.trim())
                .ne(excludeId != null, Customer::getId, excludeId));
        if (count != null && count > 0) {
            throw new BusinessException(ErrorCode.BUSINESS_RULE_VIOLATION, "客户名称已存在");
        }
    }
}
