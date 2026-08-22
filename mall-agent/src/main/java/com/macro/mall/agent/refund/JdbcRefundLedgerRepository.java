package com.macro.mall.agent.refund;

import com.macro.mall.agent.proposal.RefundRequestedEvent;
import org.springframework.dao.EmptyResultDataAccessException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Repository
public class JdbcRefundLedgerRepository implements RefundLedgerRepository {
    private final JdbcTemplate jdbcTemplate;

    public JdbcRefundLedgerRepository(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RefundClaim claim(RefundRequestedEvent event, RefundFingerprint fingerprint) {
        String existingFingerprint = findFingerprint(event.eventId());
        if (existingFingerprint != null) {
            return existingFingerprint.equals(fingerprint.value())
                    ? RefundClaim.DUPLICATE
                    : RefundClaim.CONFLICT;
        }

        jdbcTemplate.update("""
                INSERT INTO inbox_message (event_id, fingerprint)
                VALUES (?, ?)
                """, event.eventId(), fingerprint.value());
        jdbcTemplate.update("""
                INSERT INTO side_effect_ledger (
                    event_id, proposal_id, order_id, idempotency_key, fingerprint, status
                ) VALUES (?, ?, ?, ?, ?, ?)
                """,
                event.eventId(),
                event.proposalId(),
                event.orderId(),
                event.idempotencyKey(),
                fingerprint.value(),
                RefundLedgerStatus.EXECUTING.name()
        );
        return RefundClaim.NEW;
    }

    @Override
    public RefundLedgerStatus status(String eventId) {
        String status = jdbcTemplate.queryForObject(
                "SELECT status FROM side_effect_ledger WHERE event_id = ?",
                String.class,
                eventId
        );
        return RefundLedgerStatus.valueOf(status);
    }

    @Override
    public List<RefundReconciliationCandidate> findUnknown(int limit) {
        if (limit <= 0) {
            return List.of();
        }
        return jdbcTemplate.query("""
                        SELECT event_id, idempotency_key
                        FROM side_effect_ledger
                        WHERE status = 'UNKNOWN'
                        ORDER BY updated_at ASC
                        LIMIT ?
                        """,
                (resultSet, rowNumber) -> new RefundReconciliationCandidate(
                        resultSet.getString("event_id"),
                        resultSet.getString("idempotency_key")),
                limit);
    }

    @Override
    public void markSucceeded(String eventId, String refundId, String providerRefundNo) {
        jdbcTemplate.update("""
                UPDATE side_effect_ledger
                SET status = ?, refund_id = ?, provider_refund_no = ?, last_error = NULL
                WHERE event_id = ? AND status IN ('EXECUTING', 'UNKNOWN')
                """, RefundLedgerStatus.SUCCEEDED.name(), refundId, providerRefundNo, eventId);
    }

    @Override
    public void markUnknown(String eventId, String reason) {
        updateFailureState(eventId, RefundLedgerStatus.UNKNOWN, reason);
    }

    @Override
    public void markFailed(String eventId, String reason) {
        updateFailureState(eventId, RefundLedgerStatus.FAILED, reason);
    }

    private String findFingerprint(String eventId) {
        try {
            return jdbcTemplate.queryForObject(
                    "SELECT fingerprint FROM inbox_message WHERE event_id = ?",
                    String.class,
                    eventId
            );
        } catch (EmptyResultDataAccessException exception) {
            return null;
        }
    }

    private void updateFailureState(
            String eventId,
            RefundLedgerStatus status,
            String reason
    ) {
        String safeReason = reason == null ? status.name() : reason;
        if (safeReason.length() > 500) {
            safeReason = safeReason.substring(0, 500);
        }
        jdbcTemplate.update("""
                UPDATE side_effect_ledger
                SET status = ?, last_error = ?
                WHERE event_id = ? AND status IN ('EXECUTING', 'UNKNOWN')
                """, status.name(), safeReason, eventId);
    }
}
