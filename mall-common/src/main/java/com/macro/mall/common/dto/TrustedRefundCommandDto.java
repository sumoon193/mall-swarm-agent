package com.macro.mall.common.dto;

import java.math.BigDecimal;

public record TrustedRefundCommandDto(
        Long orderId,
        Long memberId,
        BigDecimal amount,
        String idempotencyKey
) {
}
