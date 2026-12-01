package com.workorder.auth;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.WebAuthenticationDetailsSource;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * 只做一件事：把 Bearer token 变成 SecurityContext 里的登录态。解析失败就保持匿名，
 * 由 Spring Security 的 entry point 统一回 401。
 *
 * <p>验签之外还要回查一次账号状态：token 只在签发那一刻代表用户，账号停用之后
 * 已发出的 token 必须立刻失效，否则「停用」在 token 生命周期内等于没做。
 *
 * <p>为什么用 {@link ObjectProvider} 取 mapper 而不是直接注入：Filter 是由
 * {@code ServletContextInitializerBeans} 在容器 refresh 早期创建的，那时 MyBatis 的
 * {@code sqlSessionTemplate} 还没就绪，直接注入会让整个应用起不来
 * （{@code BeanCreationException: userMapper → sqlSessionTemplate}）。延迟到请求线程里取，
 * 装配顺序不用动，回查的成本仍只有一次主键查询。
 */
@Component
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private static final String PREFIX = "Bearer ";

    private final JwtService jwtService;
    private final ObjectProvider<UserMapper> userMapper;

    public JwtAuthenticationFilter(JwtService jwtService, ObjectProvider<UserMapper> userMapper) {
        this.jwtService = jwtService;
        this.userMapper = userMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (StringUtils.hasText(header) && header.startsWith(PREFIX)
                && SecurityContextHolder.getContext().getAuthentication() == null) {
            jwtService.parse(header.substring(PREFIX.length())).ifPresent(user -> {
                if (!isActive(user)) {
                    // 账号已停用或已删除：不放登录态，落到匿名 → 401
                    return;
                }
                UsernamePasswordAuthenticationToken authentication =
                        new UsernamePasswordAuthenticationToken(user, null, user.getAuthorities());
                authentication.setDetails(new WebAuthenticationDetailsSource().buildDetails(request));
                SecurityContextHolder.getContext().setAuthentication(authentication);
            });
        }
        chain.doFilter(request, response);
    }

    private boolean isActive(AuthUser user) {
        User current = userMapper.getObject().selectById(user.id());
        return current != null && Boolean.TRUE.equals(current.getEnabled());
    }
}
