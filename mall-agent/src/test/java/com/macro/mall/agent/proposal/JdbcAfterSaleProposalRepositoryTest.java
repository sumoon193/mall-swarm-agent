package com.macro.mall.agent.proposal;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.jdbc.JdbcTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@JdbcTest(properties = {
        "spring.datasource.url=jdbc:h2:mem:mall_agent;MODE=MySQL;DB_CLOSE_DELAY=-1",
        "spring.sql.init.mode=never",
        "spring.cloud.nacos.config.import-check.enabled=false"
})
@Import({JdbcAfterSaleProposalRepository.class, JdbcAfterSaleProposalRepositoryTest.JsonConfig.class})
class JdbcAfterSaleProposalRepositoryTest {
    @Autowired
    private JdbcAfterSaleProposalRepository repository;
    @Autowired
    private JdbcTemplate jdbcTemplate;

    @BeforeEach
    void createSchema() {
        jdbcTemplate.execute("DROP TABLE IF EXISTS outbox_event");
        jdbcTemplate.execute("DROP TABLE IF EXISTS after_sale_proposal");
        jdbcTemplate.execute("""
                CREATE TABLE after_sale_proposal (
                    id VARCHAR(64) PRIMARY KEY,
                    order_id BIGINT NOT NULL,
                    member_id BIGINT NOT NULL,
                    merchant_order_no VARCHAR(64) NOT NULL,
                    provider VARCHAR(32) NOT NULL,
                    provider_trade_no VARCHAR(128) NOT NULL,
                    refund_amount DECIMAL(10,2) NOT NULL,
                    reason VARCHAR(500) NOT NULL,
                    policy_id VARCHAR(64) NOT NULL,
                    policy_version VARCHAR(64) NOT NULL,
                    status VARCHAR(32) NOT NULL,
                    version BIGINT NOT NULL
                )
                """);
        jdbcTemplate.execute("""
                CREATE TABLE outbox_event (
                    id VARCHAR(128) PRIMARY KEY,
                    aggregate_type VARCHAR(64) NOT NULL,
                    aggregate_id VARCHAR(64) NOT NULL,
                    event_type VARCHAR(64) NOT NULL,
                    payload CLOB NOT NULL,
                    idempotency_key VARCHAR(128) NOT NULL UNIQUE,
                    status VARCHAR(32) NOT NULL,
                    attempts INT NOT NULL DEFAULT 0
                )
                """);
    }

    @Test
    void confirmsProposalAndStoresRefundEventTogether() {
        AfterSaleProposal draft = draft();
        repository.insert(draft);
        AfterSaleProposal confirmed = draft.confirmed();

        boolean updated = repository.confirmAndEnqueue(
                draft, confirmed, RefundRequestedEvent.from(confirmed));

        assertTrue(updated);
        assertEquals(ProposalStatus.CONFIRMED, repository.findById(draft.id()).orElseThrow().status());
        assertEquals(1, jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM outbox_event WHERE aggregate_id = ?",
                Integer.class,
                draft.id()
        ));
    }

    @Test
    void staleProposalVersionDoesNotWriteAnOutboxEvent() {
        AfterSaleProposal draft = draft();
        repository.insert(draft);
        AfterSaleProposal stale = new AfterSaleProposal(
                draft.id(), draft.orderId(), draft.memberId(), draft.merchantOrderNo(),
                draft.provider(), draft.providerTradeNo(), draft.refundAmount(), draft.reason(),
                draft.policyId(), draft.policyVersion(), draft.status(), 99L);

        boolean updated = repository.confirmAndEnqueue(
                stale, stale.confirmed(), RefundRequestedEvent.from(stale.confirmed()));

        assertFalse(updated);
        assertEquals(0, jdbcTemplate.queryForObject("SELECT COUNT(*) FROM outbox_event", Integer.class));
    }

    private static AfterSaleProposal draft() {
        return new AfterSaleProposal(
                "proposal-1", 42L, 7L, "MALL-42", "ALIPAY", "ALI-9001",
                new BigDecimal("6.00"), "商品破损", "after-sale", "2026.08",
                ProposalStatus.DRAFT, 1L);
    }

    @TestConfiguration
    static class JsonConfig {
        @Bean
        ObjectMapper objectMapper() {
            return new ObjectMapper();
        }
    }
}
