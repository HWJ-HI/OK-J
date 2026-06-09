package com.okj.tracker.config;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Hibernate ddl-auto=update 不会更新 H2 枚举 CHECK 约束，需手动放宽 action 列。
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class SchemaMigrationRunner implements CommandLineRunner {

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(String... args) {
        relaxOperationLogActionColumn();
    }

    private void relaxOperationLogActionColumn() {
        try {
            jdbcTemplate.execute("ALTER TABLE operation_logs ALTER COLUMN action VARCHAR(32) NOT NULL");
            log.info("已更新 operation_logs.action 列，支持 DELETE / USER_DELETE 等操作类型");
        } catch (Exception ex) {
            log.debug("operation_logs.action 列无需迁移或表尚未创建: {}", ex.getMessage());
        }
    }
}
