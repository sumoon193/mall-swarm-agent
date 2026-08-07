package com.macro.mall.agent.refund;

import com.macro.mall.agent.proposal.RefundRequestedEvent;

import java.util.List;

public interface RefundLedgerRepository {
    RefundClaim claim(RefundRequestedEvent event, RefundFingerprint fingerprint);

    RefundLedgerStatus status(String eventId);

    List<RefundReconciliationCandidate> findUnknown(int limit);

    void markSucceeded(String eventId, String refundId, String providerRefundNo);

    void markUnknown(String eventId, String reason);

    void markFailed(String eventId, String reason);
}
