package com.macro.mall.portal.payment;

import java.math.BigDecimal;
import java.time.Instant;

public record PaymentNotification(
        PaymentProvider provider,
        String merchantOrderNo,
        String providerTradeNo,
        BigDecimal totalAmount,
        Instant paidAt
) {
}
