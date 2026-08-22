package com.macro.mall.portal.payment;

import java.math.BigDecimal;

public record TrustedPaymentReference(
        Long orderId,
        Long memberId,
        String merchantOrderNo,
        PaymentProvider provider,
        String providerTradeNo,
        BigDecimal paidAmount
) {
}
