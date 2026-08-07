package com.macro.mall.portal.payment;

public record ProviderRefundResult(
        PortalRefundStatus status,
        String providerRefundNo
) {
}
