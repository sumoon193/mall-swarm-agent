package com.macro.mall.portal.payment;

import java.math.BigDecimal;

public record ProviderRefundCommand(
        String providerTradeNo,
        String merchantOrderNo,
        BigDecimal amount,
        String outRequestNo
) {
}
