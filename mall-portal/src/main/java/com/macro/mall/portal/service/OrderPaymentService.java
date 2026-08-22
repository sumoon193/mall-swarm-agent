package com.macro.mall.portal.service;

import com.macro.mall.portal.payment.OrderPaymentRecord;
import com.macro.mall.portal.payment.PaymentNotification;
import com.macro.mall.portal.payment.TrustedPaymentReference;

public interface OrderPaymentService {
    OrderPaymentRecord recordSuccessfulPayment(PaymentNotification notification);

    TrustedPaymentReference requireTrustedReference(Long orderId, Long memberId);
}
