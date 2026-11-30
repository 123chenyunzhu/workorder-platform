package com.workorder.customer.dto;

import com.workorder.customer.Customer;

import java.time.LocalDateTime;

public record CustomerView(Long id, String name, String contactName, String contactPhone,
                           String remark, boolean enabled, LocalDateTime createdAt) {

    public static CustomerView from(Customer customer) {
        return new CustomerView(customer.getId(), customer.getName(), customer.getContactName(),
                customer.getContactPhone(), customer.getRemark(),
                Boolean.TRUE.equals(customer.getEnabled()), customer.getCreatedAt());
    }
}
