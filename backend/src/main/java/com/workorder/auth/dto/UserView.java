package com.workorder.auth.dto;

import com.workorder.auth.User;
import com.workorder.auth.Role;

public record UserView(Long id, String username, String displayName, String role, String roleLabel, boolean enabled) {

    public static UserView from(User user) {
        return new UserView(user.getId(), user.getUsername(), user.getDisplayName(),
                user.getRole().name(), user.getRole().label(), Boolean.TRUE.equals(user.getEnabled()));
    }
}
