package com.workorder.auth;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    private static final String SECRET = "unit-test-secret-0123456789-abcdefghij";

    @Test
    @DisplayName("签发的 token 能解析回同一个登录态")
    void issueAndParse() {
        JwtService jwtService = new JwtService(SECRET, Duration.ofHours(2));
        AuthUser user = new AuthUser(7L, "agent1", "李工", Role.AGENT);

        String token = jwtService.issue(user);

        assertThat(jwtService.parse(token)).hasValueSatisfying(parsed -> {
            assertThat(parsed.id()).isEqualTo(7L);
            assertThat(parsed.username()).isEqualTo("agent1");
            assertThat(parsed.displayName()).isEqualTo("李工");
            assertThat(parsed.role()).isEqualTo(Role.AGENT);
        });
        assertThat(jwtService.ttlSeconds()).isEqualTo(7200);
    }

    @Test
    @DisplayName("篡改过的 token 解析为空，不抛异常")
    void tamperedTokenIsEmpty() {
        JwtService jwtService = new JwtService(SECRET, Duration.ofHours(1));
        String token = jwtService.issue(new AuthUser(1L, "admin", "管理员", Role.ADMIN));

        assertThat(jwtService.parse(token + "x")).isEmpty();
        assertThat(jwtService.parse("not-a-jwt")).isEmpty();
    }

    @Test
    @DisplayName("过期 token 解析为空")
    void expiredTokenIsEmpty() {
        JwtService jwtService = new JwtService(SECRET, Duration.ofHours(1));
        String expired = Jwts.builder()
                .subject("1")
                .claim("username", "admin")
                .claim("name", "管理员")
                .claim("role", "ADMIN")
                .issuedAt(Date.from(Instant.now().minusSeconds(7200)))
                .expiration(Date.from(Instant.now().minusSeconds(3600)))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8)))
                .compact();

        assertThat(jwtService.parse(expired)).isEmpty();
    }

    @Test
    @DisplayName("密钥不足 32 字节时启动即失败，而不是运行期才报错")
    void shortSecretFailsFast() {
        assertThatThrownBy(() -> new JwtService("too-short", Duration.ofHours(1)))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("32");
    }
}
