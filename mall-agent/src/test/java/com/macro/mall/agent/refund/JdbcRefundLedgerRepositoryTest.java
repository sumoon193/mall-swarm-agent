package com.macro.mall.agent.refund;

import com.macro.mall.agent.proposal.RefundRequestedEvent;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;

@JdbcTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:mall_refund;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.sql.init.mode=never",
        "spring.cloud.nacos.config.import-check.enabled=false"
})
@Import(JdbcRefundLedgerRepository.class)
class JdbcRefundLedgerRepositoryTest {
    @Autowired
    private JdbcRefundLedgerRepository repository;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void createSchema() {
        jdbcTemplate.execute("DROP TABLE IF EXISTS side_effect_ledger");
        jdbcTemplate.execute("DROP TABLE IF EXISTS inbox_message");
        jdbcTemplate.execute("""
                CREATE TABLE inbox_message (
                    event_id VARCHAR(128) PRIMARY KEY,
                    fingerprint VARCHAR(64) NOT NULL,
                    received_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """);
        jdbcTemplate.execute("""
                CREATE TABLE side_effect_ledger (
                    event_id VARCHAR(128) PRIMARY KEY,
                    proposal_id VARCHAR(64) NOT NULL,
                    order_id BIGINT NOT NULL,
                    idempotency_key VARCHAR(128) NOT NULL UNIQUE,
                    fingerprint VARCHAR(64) NOT NULL,
                    status VARCHAR(32) NOT NULL,
                    refund_id VARCHAR(128),
                    provider_refund_no VARCHAR(128),
                    last_error VARCHAR(500),
                    updated_at TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP
                )
                """);
    }

    @Test
    void claimsInboxAndLedgerOnce() {
        RefundRequestedEvent event = event();
        RefundFingerprint fingerprint = RefundFingerprint.of(event);

        assertEquals(RefundClaim.NEW, repository.claim(event, fingerprint));
        assertEquals(RefundClaim.DUPLICATE, repository.claim(event, fingerprint));
        assertEquals(1, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM inbox_message", Integer.class));
        assertEquals(1, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM side_effect_ledger", Integer.class));
        assertEquals(RefundLedgerStatus.EXECUTING, repository.status(event.eventId()));
    }

    @Test
    void rejectsEventIdReuseWithAnotherFingerprint() {
        RefundRequestedEvent event = event();
        assertEquals(RefundClaim.NEW, repository.claim(event, RefundFingerprint.of(event)));

        assertEquals(RefundClaim.CONFLICT,
                repository.claim(event, new RefundFingerprint("different")));
    }

    @Test
    void findsOnlyUnknownReconciliationCandidates() {
        RefundRequestedEvent unknown = event();
        repository.claim(unknown, RefundFingerprint.of(unknown));
        repository.markUnknown(unknown.eventId(), "timeout");

        RefundRequestedEvent succeeded = new RefundRequestedEvent(
                "event-2", "proposal-2", 43L, 7L, "ALIPAY",
                new BigDecimal("1.00"), "refund:proposal-2:v2");
        repository.claim(succeeded, RefundFingerprint.of(succeeded));
        repository.markSucceeded(succeeded.eventId(), "refund-2", "provider-2");

        List<RefundReconciliationCandidate> candidates = repository.findUnknown(20);

        assertEquals(List.of(new RefundReconciliationCandidate(
                unknown.eventId(), unknown.idempotencyKey())), candidates);
    }

    private static RefundRequestedEvent event() {
        return new RefundRequestedEvent(
                "event-1", "proposal-1", 42L, 7L, "ALIPAY",
                new BigDecimal("6.00"), "refund:proposal-1:v2");
    }
}
