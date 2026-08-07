package com.macro.mall.portal.payment;

public record PortalRefundRecord(
        String refundId,
        String idempotencyKey,
        String merchantOrderNo,
        String providerTradeNo,
        PortalRefundStatus status
) {
}
