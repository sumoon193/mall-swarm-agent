package com.macro.mall.agent.proposal;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertFalse;

class RefundRequestedEventTest {
    @Test
    void eventDoesNotCarryProviderTradeNumber() throws Exception {
        AfterSaleProposal proposal = new AfterSaleProposal(
                "proposal-1", 42L, 7L, "MALL-42", "ALIPAY", "ALI-9001",
                new BigDecimal("6.00"), "商品破损", "after-sale", "2026.08",
                ProposalStatus.CONFIRMED, 2L);

        String payload = new ObjectMapper().writeValueAsString(
                RefundRequestedEvent.from(proposal));

        assertFalse(payload.contains("providerTradeNo"));
        assertFalse(payload.contains("ALI-9001"));
    }
}
