package com.workorder.auth.dto;

import com.workorder.auth.Role;
import com.workorder.common.validation.EnumValue;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record UserCreateRequest(
        @NotBlank(message = "用户名不能为空")
        @Size(min = 3, max = 32, message = "用户名长度 3-32")
        String username,

        @NotBlank(message = "密码不能为空")
        @Size(min = 8, max = 64, message = "密码长度 8-64")
        String password,

        @NotBlank(message = "姓名不能为空")
        @Size(max = 32, message = "姓名最长 32 个字符")
        String displayName,

        @NotBlank(message = "角色不能为空")
        @EnumValue(value = Role.class, message = "角色只能是 EMPLOYEE/AGENT/ADMIN")
        String role
) {
}
