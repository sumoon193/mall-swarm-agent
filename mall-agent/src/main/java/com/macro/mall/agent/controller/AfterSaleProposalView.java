package com.macro.mall.agent.controller;

import com.macro.mall.agent.proposal.AfterSaleProposal;

import java.math.BigDecimal;

public record AfterSaleProposalView(
        String proposalId,
        Long orderId,
        BigDecimal refundAmount,
        String reason,
        String policyId,
        String policyVersion,
        String status,
        long version
) {
    public static AfterSaleProposalView from(AfterSaleProposal proposal) {
        return new AfterSaleProposalView(
                proposal.id(),
                proposal.orderId(),
                proposal.refundAmount(),
                proposal.reason(),
                proposal.policyId(),
                proposal.policyVersion(),
                proposal.status().name(),
                proposal.version());
    }
}
