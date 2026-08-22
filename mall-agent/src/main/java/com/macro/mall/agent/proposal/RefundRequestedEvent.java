package com.macro.mall.agent.proposal;

import java.math.BigDecimal;

public record RefundRequestedEvent(
        String eventId,
        String proposalId,
        Long orderId,
        Long memberId,
        String provider,
        BigDecimal refundAmount,
        String idempotencyKey
) {
    public static RefundRequestedEvent from(AfterSaleProposal confirmed) {
        String idempotencyKey = "refund:" + confirmed.id() + ":v" + confirmed.version();
        return new RefundRequestedEvent(
                idempotencyKey,
                confirmed.id(),
                confirmed.orderId(),
                confirmed.memberId(),
                confirmed.provider(),
                confirmed.refundAmount(),
                idempotencyKey
        );
    }
}
