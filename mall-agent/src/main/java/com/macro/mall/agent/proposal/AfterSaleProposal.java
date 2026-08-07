package com.macro.mall.agent.proposal;

import java.math.BigDecimal;

public record AfterSaleProposal(
        String id,
        Long orderId,
        Long memberId,
        String merchantOrderNo,
        String provider,
        String providerTradeNo,
        BigDecimal refundAmount,
        String reason,
        String policyId,
        String policyVersion,
        ProposalStatus status,
        long version
) {
    public AfterSaleProposal confirmed() {
        if (status != ProposalStatus.DRAFT) {
            throw new ProposalStateException("only a draft proposal can be confirmed");
        }
        return new AfterSaleProposal(
                id,
                orderId,
                memberId,
                merchantOrderNo,
                provider,
                providerTradeNo,
                refundAmount,
                reason,
                policyId,
                policyVersion,
                ProposalStatus.CONFIRMED,
                version + 1
        );
    }
}
