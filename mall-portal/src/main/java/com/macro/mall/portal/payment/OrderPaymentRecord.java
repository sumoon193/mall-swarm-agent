package com.macro.mall.portal.payment;

import java.math.BigDecimal;
import java.time.Instant;

public record OrderPaymentRecord(
        Long id,
        Long orderId,
        String merchantOrderNo,
        PaymentProvider provider,
        String providerTradeNo,
        BigDecimal amount,
        PaymentStatus status,
        Instant paidAt
) {
}
