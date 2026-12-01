package com.workorder;

import com.workorder.auth.JwtAuthenticationFilter;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.test.context.ActiveProfiles;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * 把整个应用起一次。
 *
 * <p>存在的理由很具体：`JwtAuthenticationFilter` 一度直接注入 `UserMapper`，所有单测都是 new 出来的，
 * 谁都没碰过真实装配顺序，于是 CI 全绿、线上部署时容器起不来（Filter 在 refresh 早期就被创建，
 * 那时 MyBatis 的 `sqlSessionTemplate` 还没就绪）。这个测试就是为了让「起不来」在 CI 里先炸。
 *
 * <p>用 H2 而不是真库：这里要验的是 bean 图的装配顺序，不是 SQL；真库留给 Testcontainers 那一步。
 */
@SpringBootTest
@ActiveProfiles("context")
class ApplicationContextTest {

    @Autowired
    private ApplicationContext context;

    @Test
    @DisplayName("应用上下文能完整装配，安全过滤器链上的 bean 都在")
    void contextLoads() {
        assertThat(context.getBean(JwtAuthenticationFilter.class)).isNotNull();
        assertThat(context.containsBean("userMapper")).isTrue();
    }
}
