package com.workorder.auth;

import com.workorder.common.BusinessException;
import com.workorder.common.ErrorCode;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;

/**
 * 取当前登录人。业务代码不直接摸 SecurityContextHolder。
 */
@Component
public class CurrentUser {

    public AuthUser require() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !(authentication.getPrincipal() instanceof AuthUser user)) {
            throw new BusinessException(ErrorCode.UNAUTHORIZED);
        }
        return user;
    }

    public Long id() {
        return require().id();
    }

    public Role role() {
        return require().role();
    }
}
