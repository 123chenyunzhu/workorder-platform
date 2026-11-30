package com.workorder.auth;

import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.workorder.auth.dto.LoginRequest;
import com.workorder.auth.dto.LoginResponse;
import com.workorder.auth.dto.UserView;
import com.workorder.common.BusinessException;
import com.workorder.common.ErrorCode;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;

@Service
public class AuthService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;
    private final JwtService jwtService;

    public AuthService(UserMapper userMapper, PasswordEncoder passwordEncoder, JwtService jwtService) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
        this.jwtService = jwtService;
    }

    public LoginResponse login(LoginRequest request) {
        User user = userMapper.selectOne(Wrappers.<User>lambdaQuery()
                .eq(User::getUsername, request.username())
                .last("limit 1"));
        // 用户不存在与密码错误返回同一个错误，避免枚举用户名
        if (user == null || !passwordEncoder.matches(request.password(), user.getPasswordHash())) {
            throw new BusinessException(ErrorCode.BAD_CREDENTIALS);
        }
        if (!Boolean.TRUE.equals(user.getEnabled())) {
            throw new BusinessException(ErrorCode.FORBIDDEN, "账号已停用，请联系管理员");
        }
        AuthUser authUser = new AuthUser(user.getId(), user.getUsername(), user.getDisplayName(), user.getRole());
        return new LoginResponse(jwtService.issue(authUser), jwtService.ttlSeconds(), UserView.from(user));
    }

    public UserView me(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw BusinessException.notFound("用户");
        }
        return UserView.from(user);
    }
}
