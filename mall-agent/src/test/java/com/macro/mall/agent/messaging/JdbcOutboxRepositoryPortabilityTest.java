package com.macro.mall.agent.messaging;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.sql.Timestamp;

import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class JdbcOutboxRepositoryPortabilityTest {
    @Test
    void retryUpdateUsesBoundTimestampInsteadOfDatabaseSpecificDateFunctions() {
        CapturingJdbcTemplate jdbcTemplate = new CapturingJdbcTemplate();
        JdbcOutboxRepository repository = new JdbcOutboxRepository(jdbcTemplate);

        repository.markRetry("event-1", "broker nack");

        assertFalse(jdbcTemplate.sql.contains("DATEADD"));
        assertTrue(jdbcTemplate.hasTimestampArgument);
    }

    private static final class CapturingJdbcTemplate extends JdbcTemplate {
        private String sql = "";
        private boolean hasTimestampArgument;

        @Override
        public <T> T queryForObject(String sql, Class<T> requiredType, Object... args) {
            return requiredType.cast(3);
        }

        @Override
        public int update(String sql, Object... args) {
            this.sql = sql;
            for (Object argument : args) {
                if (argument instanceof Timestamp) {
                    hasTimestampArgument = true;
                }
            }
            return 1;
        }
    }
}
