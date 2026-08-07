package com.macro.mall.portal.payment;

/**
 * Provider lookup keys are read from the trusted Portal refund ledger.
 * Callers never provide a provider transaction number.
 */
public record ProviderRefundQuery(
        String providerTradeNo,
        String merchantOrderNo,
        String outRequestNo
) {
}
