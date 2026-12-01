package com.workorder.auth;

import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.workorder.auth.dto.UserCreateRequest;
import com.workorder.auth.dto.UserUpdateRequest;
import com.workorder.auth.dto.UserView;
import com.workorder.common.BusinessException;
import com.workorder.common.ErrorCode;
import com.workorder.common.LikePattern;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
public class UserService {

    private final UserMapper userMapper;
    private final PasswordEncoder passwordEncoder;

    public UserService(UserMapper userMapper, PasswordEncoder passwordEncoder) {
        this.userMapper = userMapper;
        this.passwordEncoder = passwordEncoder;
    }

    public List<UserView> list(Role role, Boolean enabled, String keyword) {
        LambdaQueryWrapper<User> query = Wrappers.<User>lambdaQuery()
                .eq(role != null, User::getRole, role)
                .eq(enabled != null, User::getEnabled, enabled)
                .orderByAsc(User::getId);
        if (StringUtils.hasText(keyword)) {
            String pattern = LikePattern.literal(keyword.trim());
            query.and(w -> w.like(User::getUsername, pattern).or().like(User::getDisplayName, pattern));
        }
        return userMapper.selectList(query).stream().map(UserView::from).toList();
    }

    @Transactional
    public UserView create(UserCreateRequest request) {
        Long exists = userMapper.selectCount(Wrappers.<User>lambdaQuery().eq(User::getUsername, request.username()));
        if (exists != null && exists > 0) {
            throw new BusinessException(ErrorCode.BUSINESS_RULE_VIOLATION, "用户名已存在");
        }
        LocalDateTime now = LocalDateTime.now();
        User user = new User();
        user.setUsername(request.username());
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        user.setDisplayName(request.displayName());
        user.setRole(Role.valueOf(request.role()));
        user.setEnabled(true);
        user.setCreatedAt(now);
        user.setUpdatedAt(now);
        userMapper.insert(user);
        return UserView.from(user);
    }

    @Transactional
    public UserView update(Long id, UserUpdateRequest request) {
        User user = userMapper.selectById(id);
        if (user == null) {
            throw BusinessException.notFound("用户");
        }
        if (StringUtils.hasText(request.displayName())) {
            user.setDisplayName(request.displayName());
        }
        if (StringUtils.hasText(request.role())) {
            user.setRole(Role.valueOf(request.role()));
        }
        if (request.enabled() != null) {
            user.setEnabled(request.enabled());
        }
        if (StringUtils.hasText(request.password())) {
            user.setPasswordHash(passwordEncoder.encode(request.password()));
        }
        user.setUpdatedAt(LocalDateTime.now());
        userMapper.updateById(user);
        return UserView.from(user);
    }

    /**
     * 批量取姓名，供工单列表/时间线回填。
     */
    public Map<Long, String> displayNames(Collection<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            return Map.of();
        }
        return userMapper.selectBatchIds(ids).stream()
                .collect(Collectors.toMap(User::getId, User::getDisplayName));
    }

    /**
     * 被指派的处理人必须存在、启用、且是 AGENT 或 ADMIN。工单上下文只调用这个方法，不自己查表。
     */
    public User requireAssignable(Long userId) {
        User user = userMapper.selectById(userId);
        if (user == null) {
            throw BusinessException.notFound("处理人");
        }
        if (!Boolean.TRUE.equals(user.getEnabled())) {
            throw new BusinessException(ErrorCode.BUSINESS_RULE_VIOLATION, "处理人已停用");
        }
        if (!user.getRole().isStaff()) {
            throw new BusinessException(ErrorCode.BUSINESS_RULE_VIOLATION, "只能指派给处理人或管理员");
        }
        return user;
    }
}
