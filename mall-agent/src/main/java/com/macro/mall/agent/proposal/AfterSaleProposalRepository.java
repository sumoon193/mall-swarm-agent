package com.macro.mall.agent.proposal;

import java.util.Optional;

public interface AfterSaleProposalRepository {
    void insert(AfterSaleProposal proposal);

    Optional<AfterSaleProposal> findById(String proposalId);

    boolean confirmAndEnqueue(
            AfterSaleProposal expected,
            AfterSaleProposal confirmed,
            RefundRequestedEvent event
    );
}
