package com.macro.mall.portal.payment;

public interface AlipayRefundGateway {
    ProviderRefundResult refund(ProviderRefundCommand command);

    ProviderRefundResult query(ProviderRefundQuery query);
}
