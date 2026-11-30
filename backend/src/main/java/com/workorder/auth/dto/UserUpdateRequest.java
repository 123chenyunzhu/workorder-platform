package com.workorder.auth.dto;

import com.workorder.auth.Role;
import com.workorder.common.validation.EnumValue;
import jakarta.validation.constraints.Size;

public record UserUpdateRequest(
        @Size(max = 32, message = "姓名最长 32 个字符")
        String displayName,

        @EnumValue(value = Role.class, message = "角色只能是 EMPLOYEE/AGENT/ADMIN")
        String role,

        Boolean enabled,

        @Size(min = 8, max = 64, message = "密码长度 8-64")
        String password
) {
}
