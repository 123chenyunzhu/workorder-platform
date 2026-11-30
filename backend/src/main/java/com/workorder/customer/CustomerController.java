package com.workorder.customer;

import com.workorder.common.ApiResponse;
import com.workorder.customer.dto.CustomerRequest;
import com.workorder.customer.dto.CustomerView;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@Tag(name = "客户")
@RestController
@RequestMapping("/api/customers")
public class CustomerController {

    private final CustomerService customerService;

    public CustomerController(CustomerService customerService) {
        this.customerService = customerService;
    }

    @Operation(summary = "客户列表")
    @GetMapping
    public ApiResponse<List<CustomerView>> list(@RequestParam(required = false) String keyword,
                                                @RequestParam(required = false) Boolean enabled) {
        return ApiResponse.ok(customerService.list(keyword, enabled));
    }

    @Operation(summary = "新建客户")
    @PostMapping
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<CustomerView> create(@Valid @RequestBody CustomerRequest request) {
        return ApiResponse.ok(customerService.create(request));
    }

    @Operation(summary = "修改客户")
    @PutMapping("/{id}")
    @PreAuthorize("hasRole('ADMIN')")
    public ApiResponse<CustomerView> update(@PathVariable Long id, @Valid @RequestBody CustomerRequest request) {
        return ApiResponse.ok(customerService.update(id, request));
    }
}
