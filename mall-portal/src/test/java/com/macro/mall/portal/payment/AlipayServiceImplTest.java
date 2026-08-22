package com.macro.mall.portal.payment;

import com.alipay.api.AlipayClient;
import com.macro.mall.portal.config.AlipayConfig;
import com.macro.mall.portal.service.OrderPaymentService;
import com.macro.mall.portal.service.impl.AlipayServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class AlipayServiceImplTest {

    @Mock
    private AlipayClient alipayClient;
    @Mock
    private AlipayNotificationVerifier notificationVerifier;
    @Mock
    private OrderPaymentService orderPaymentService;

    private AlipayServiceImpl service;

    @BeforeEach
    void setUp() {
        AlipayConfig config = new AlipayConfig();
        config.setAppId("app-expected");
        config.setSellerId("seller-expected");
        service = new AlipayServiceImpl(config, alipayClient, notificationVerifier, orderPaymentService);
    }

    @Test
    void recordsOnlyACompleteVerifiedCallbackForTheConfiguredMerchant() {
        Map<String, String> params = validCallback();
        when(notificationVerifier.verify(params)).thenReturn(true);

        assertEquals("success", service.notify(params));

        ArgumentCaptor<PaymentNotification> notification = ArgumentCaptor.forClass(PaymentNotification.class);
        verify(orderPaymentService).recordSuccessfulPayment(notification.capture());
        assertEquals("MALL-42", notification.getValue().merchantOrderNo());
        assertEquals("ALI-9001", notification.getValue().providerTradeNo());
        assertEquals(new BigDecimal("10.00"), notification.getValue().totalAmount());
        assertEquals(Instant.parse("2026-08-06T02:15:30Z"), notification.getValue().paidAt());
    }

    @Test
    void rejectsCallbackForAnotherAlipayApplication() {
        Map<String, String> params = validCallback();
        params.put("app_id", "app-attacker");
        when(notificationVerifier.verify(params)).thenReturn(true);

        assertEquals("failure", service.notify(params));

        verify(orderPaymentService, never()).recordSuccessfulPayment(any());
    }

    @Test
    void rejectsCallbackForAnotherSeller() {
        Map<String, String> params = validCallback();
        params.put("seller_id", "seller-attacker");
        when(notificationVerifier.verify(params)).thenReturn(true);

        assertEquals("failure", service.notify(params));

        verify(orderPaymentService, never()).recordSuccessfulPayment(any());
    }

    @Test
    void rejectsUnsignedCallback() {
        Map<String, String> params = validCallback();
        when(notificationVerifier.verify(params)).thenReturn(false);

        assertEquals("failure", service.notify(params));

        verify(orderPaymentService, never()).recordSuccessfulPayment(any());
    }

    private static Map<String, String> validCallback() {
        Map<String, String> params = new HashMap<>();
        params.put("app_id", "app-expected");
        params.put("seller_id", "seller-expected");
        params.put("trade_status", "TRADE_SUCCESS");
        params.put("out_trade_no", "MALL-42");
        params.put("trade_no", "ALI-9001");
        params.put("total_amount", "10.00");
        params.put("gmt_payment", "2026-08-06 10:15:30");
        return params;
    }
}
