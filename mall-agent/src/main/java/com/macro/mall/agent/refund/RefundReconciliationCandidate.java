package com.macro.mall.agent.refund;

public record RefundReconciliationCandidate(
        String eventId,
        String idempotencyKey
) {
}
