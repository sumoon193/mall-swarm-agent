package com.macro.mall.agent.messaging;

import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;

@Repository
public class JdbcOutboxRepository implements OutboxRepository {
    private final JdbcTemplate jdbcTemplate;

    public JdbcOutboxRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    public List<OutboxMessage> findPending(int limit) {
        return jdbcTemplate.query("""
                        SELECT id, payload, attempts
                        FROM outbox_event
                        WHERE status = 'PENDING' AND available_at <= CURRENT_TIMESTAMP
                        ORDER BY created_at
                        LIMIT ?
                        """,
                (resultSet, rowNumber) -> new OutboxMessage(
                        resultSet.getString("id"),
                        resultSet.getString("payload"),
                        resultSet.getInt("attempts")
                ),
                limit
        );
    }

    @Override
    public void markPublished(String eventId) {
        jdbcTemplate.update("""
                UPDATE outbox_event
                SET status = 'PUBLISHED', published_at = CURRENT_TIMESTAMP, last_error = NULL
                WHERE id = ? AND status = 'PENDING'
                """, eventId);
    }

    @Override
    public void markRetry(String eventId, String reason) {
        String safeReason = reason == null ? "broker confirmation failed" : reason;
        if (safeReason.length() > 500) {
            safeReason = safeReason.substring(0, 500);
        }
        Integer attempts = jdbcTemplate.queryForObject(
                "SELECT attempts FROM outbox_event WHERE id = ? AND status = 'PENDING'",
                Integer.class,
                eventId);
        if (attempts == null) {
            return;
        }
        long delaySeconds = attempts >= 6 ? 60L : 1L << Math.max(0, attempts);
        Timestamp availableAt = Timestamp.from(Instant.now().plusSeconds(delaySeconds));
        jdbcTemplate.update("""
                UPDATE outbox_event
                SET attempts = attempts + 1,
                    last_error = ?,
                    available_at = ?
                WHERE id = ? AND status = 'PENDING'
                """, safeReason, availableAt, eventId);
    }
}
