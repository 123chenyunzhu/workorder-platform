package com.workorder.auth;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Duration;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

class JwtAuthenticationFilterTest {

    private final JwtService jwtService = new JwtService("unit-test-secret-0123456789-abcdefghij", Duration.ofHours(1));
    private final UserMapper userMapper = mock(UserMapper.class);
    private final JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwtService, providerOf(userMapper));

    /** 线上注入的是 ObjectProvider（见类注释）：这里给一个只实现取对象的最小实现。 */
    private static ObjectProvider<UserMapper> providerOf(UserMapper mapper) {
        return new ObjectProvider<>() {
            @Override
            public UserMapper getObject() {
                return mapper;
            }
        };
    }

    private static User account(long id, boolean enabled) {
        User user = new User();
        user.setId(id);
        user.setUsername("agent" + id);
        user.setDisplayName("李工");
        user.setRole(Role.AGENT);
        user.setEnabled(enabled);
        return user;
    }

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("带 Bearer token 的请求会建立登录态")
    void setsAuthenticationForValidToken() throws Exception {
        String token = jwtService.issue(new AuthUser(2L, "agent1", "李工", Role.AGENT));
        when(userMapper.selectById(2L)).thenReturn(account(2L, true));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/tickets");
        request.addHeader("Authorization", "Bearer " + token);

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        var authentication = SecurityContextHolder.getContext().getAuthentication();
        assertThat(authentication).isNotNull();
        assertThat(authentication.getPrincipal()).isInstanceOf(AuthUser.class);
        assertThat(((AuthUser) authentication.getPrincipal()).role()).isEqualTo(Role.AGENT);
    }

    @Test
    @DisplayName("没有 token 的请求保持匿名，交给 entry point 回 401")
    void staysAnonymousWithoutToken() throws Exception {
        filter.doFilter(new MockHttpServletRequest("GET", "/api/tickets"),
                new MockHttpServletResponse(), new MockFilterChain());

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    @DisplayName("账号已停用：旧 token 不再建立登录态（DEF-003 回归）")
    void rejectsTokenOfDisabledAccount() throws Exception {
        String token = jwtService.issue(new AuthUser(2L, "agent1", "李工", Role.AGENT));
        when(userMapper.selectById(2L)).thenReturn(account(2L, false));
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/tickets");
        request.addHeader("Authorization", "Bearer " + token);

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    @DisplayName("格式错误的 Authorization 头不会被当成登录态")
    void ignoresMalformedHeader() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/tickets");
        request.addHeader("Authorization", "Basic abc");

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }
}
