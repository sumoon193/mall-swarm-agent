package com.macro.mall.common.dto;

import java.math.BigDecimal;

public record TrustedPaymentReferenceDto(
        Long orderId,
        Long memberId,
        String merchantOrderNo,
        String provider,
        String providerTradeNo,
        BigDecimal paidAmount
) {
}
