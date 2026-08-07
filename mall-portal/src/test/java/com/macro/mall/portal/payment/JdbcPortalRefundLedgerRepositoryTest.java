package com.macro.mall.portal.payment;

import com.macro.mall.common.dto.RefundExecutionResultDto;
import com.macro.mall.common.dto.TrustedRefundCommandDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;

@JdbcTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:mall_portal_refund;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.sql.init.mode=never",
        "spring.cloud.nacos.config.import-check.enabled=false",
        "spring.cloud.nacos.config.enabled=false",
        "spring.cloud.nacos.discovery.enabled=false",
        "spring.cloud.config.enabled=false"
})
@Import(JdbcPortalRefundLedgerRepository.class)
@ActiveProfiles("test")
class JdbcPortalRefundLedgerRepositoryTest {
    @Autowired
    private JdbcPortalRefundLedgerRepository repository;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void createSchema() {
        jdbcTemplate.execute("DROP TABLE IF EXISTS oms_refund_ledger");
        jdbcTemplate.execute("""
                CREATE TABLE oms_refund_ledger (
                    refund_id VARCHAR(64) PRIMARY KEY,
                    idempotency_key VARCHAR(128) NOT NULL UNIQUE,
                    order_id BIGINT NOT NULL,
                    member_id BIGINT NOT NULL,
                    merchant_order_no VARCHAR(64) NOT NULL,
                    provider VARCHAR(32) NOT NULL,
                    provider_trade_no VARCHAR(128) NOT NULL,
                    amount DECIMAL(10,2) NOT NULL,
                    fingerprint CHAR(64) NOT NULL,
                    status VARCHAR(32) NOT NULL,
                    provider_refund_no VARCHAR(128),
                    last_error VARCHAR(128)
                )
                """);
    }

    @Test
    void claimsOnceAndTreatsExactReplayAsDuplicate() {
        TrustedRefundCommandDto command = command(new BigDecimal("6.00"));
        TrustedPaymentReference reference = reference();

        assertEquals(PortalRefundClaim.NEW,
                repository.claim("refund-1", command, reference, "fingerprint-1"));
        assertEquals(PortalRefundClaim.DUPLICATE,
                repository.claim("refund-2", command, reference, "fingerprint-1"));
    }

    @Test
    void rejectsIdempotencyKeyReuseWithDifferentFingerprint() {
        TrustedRefundCommandDto command = command(new BigDecimal("6.00"));
        repository.claim("refund-1", command, reference(), "fingerprint-1");

        assertEquals(PortalRefundClaim.CONFLICT,
                repository.claim("refund-2", command(new BigDecimal("5.00")),
                        reference(), "fingerprint-2"));
    }

    @Test
    void persistsFinalAndUnknownStatuses() {
        TrustedRefundCommandDto success = command(new BigDecimal("6.00"));
        repository.claim("refund-1", success, reference(), "fingerprint-1");
        repository.markSucceeded(success.idempotencyKey(), "refund-1", "ALI-R-1");

        RefundExecutionResultDto stored = repository.getResult(success.idempotencyKey());
        assertEquals("SUCCEEDED", stored.status());
        assertEquals("ALI-R-1", stored.providerRefundNo());

        TrustedRefundCommandDto uncertain = new TrustedRefundCommandDto(
                42L, 7L, new BigDecimal("1.00"), "refund:proposal-2:v2");
        repository.claim("refund-2", uncertain, reference(), "fingerprint-2");
        repository.markUnknown(uncertain.idempotencyKey(), "SocketTimeoutException");
        assertEquals("UNKNOWN", repository.getResult(uncertain.idempotencyKey()).status());
    }

    @Test
    void loadsTrustedProviderReferenceForUnknownReconciliation() {
        TrustedRefundCommandDto command = command(new BigDecimal("6.00"));
        repository.claim("refund-1", command, reference(), "fingerprint-1");

        PortalRefundRecord record = repository.getRecord(command.idempotencyKey());

        assertEquals("refund-1", record.refundId());
        assertEquals("MALL-42", record.merchantOrderNo());
        assertEquals("ALI-9001", record.providerTradeNo());
        assertEquals(PortalRefundStatus.UNKNOWN, record.status());
    }

    private static TrustedRefundCommandDto command(BigDecimal amount) {
        return new TrustedRefundCommandDto(42L, 7L, amount, "refund:proposal-1:v2");
    }

    private static TrustedPaymentReference reference() {
        return new TrustedPaymentReference(
                42L, 7L, "MALL-42", PaymentProvider.ALIPAY,
                "ALI-9001", new BigDecimal("10.00"));
    }
}
