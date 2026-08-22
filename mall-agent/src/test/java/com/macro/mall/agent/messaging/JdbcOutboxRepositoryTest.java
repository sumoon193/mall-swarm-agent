package com.macro.mall.agent.messaging;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.sql.Timestamp;
import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;

@JdbcTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:mall_agent_outbox;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.sql.init.mode=never",
        "spring.cloud.nacos.config.import-check.enabled=false"
})
@Import(JdbcOutboxRepository.class)
@ActiveProfiles("test")
class JdbcOutboxRepositoryTest {
    @Autowired
    private JdbcOutboxRepository repository;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void createSchema() {
        jdbcTemplate.execute("DROP TABLE IF EXISTS outbox_event");
        jdbcTemplate.execute("""
                CREATE TABLE outbox_event (
                    id VARCHAR(128) PRIMARY KEY,
                    payload CLOB NOT NULL,
                    status VARCHAR(32) NOT NULL,
                    attempts INT NOT NULL,
                    last_error VARCHAR(500),
                    available_at TIMESTAMP NOT NULL,
                    created_at TIMESTAMP NOT NULL,
                    published_at TIMESTAMP
                )
                """);
    }

    @Test
    void schedulesPortableExponentialBackoffWithoutDatabaseSpecificFunctions() {
        jdbcTemplate.update("""
                INSERT INTO outbox_event (
                    id, payload, status, attempts, available_at, created_at
                ) VALUES (?, ?, 'PENDING', 3, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP)
                """, "event-1", "{}");
        Instant before = Instant.now();

        repository.markRetry("event-1", "broker nack");

        assertEquals(4, jdbcTemplate.queryForObject(
                "SELECT attempts FROM outbox_event WHERE id = 'event-1'", Integer.class));
        assertEquals("broker nack", jdbcTemplate.queryForObject(
                "SELECT last_error FROM outbox_event WHERE id = 'event-1'", String.class));
        Timestamp availableAt = jdbcTemplate.queryForObject(
                "SELECT available_at FROM outbox_event WHERE id = 'event-1'", Timestamp.class);
        assertFalse(availableAt.toInstant().isBefore(before.plusSeconds(7)));
    }
}
