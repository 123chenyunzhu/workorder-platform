package com.workorder.infra;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.flyway.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Profile;

/**
 * 迁移失败后的修复入口，只在 {@code flyway-repair} profile 下生效。
 *
 * <p>为什么会用到它：容器在一次迁移中途被杀掉，`flyway_schema_history` 里会留下一条
 * `success = 0` 的记录，之后每次启动都会在 <em>校验</em> 阶段直接失败
 * （{@code Validate failed: Detected failed migration to version N}），
 * 应用连启动的机会都没有，只能靠人在库上手工改——所以把它做成开关：
 *
 * <pre>
 * 设置环境变量 SPRING_PROFILES_ACTIVE=flyway-repair 并部署一次 → repair() 清掉失败记录、migrate() 重放
 * 修好之后把这个变量删掉，别长期留着：自动 repair 会掩盖真正的 schema 漂移。
 * </pre>
 */
@Configuration
@Profile("flyway-repair")
class FlywayRepairConfig {

    private static final Logger log = LoggerFactory.getLogger(FlywayRepairConfig.class);

    @Bean
    FlywayMigrationStrategy repairThenMigrate() {
        return flyway -> {
            log.warn("flyway-repair profile 生效：先 repair 清理失败记录，再 migrate");
            flyway.repair();
            flyway.migrate();
        };
    }
}
