package com.workorder.customer.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

public record CustomerRequest(
        @NotBlank(message = "客户名称不能为空")
        @Size(max = 64, message = "客户名称最长 64 个字符")
        String name,

        @Size(max = 32, message = "联系人最长 32 个字符")
        String contactName,

        @Pattern(regexp = "^$|^[0-9+\\-() ]{5,20}$", message = "联系电话格式不正确")
        String contactPhone,

        @Size(max = 255, message = "备注最长 255 个字符")
        String remark,

        Boolean enabled
) {
}
