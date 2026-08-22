package com.macro.mall.portal.payment;

import com.macro.mall.common.api.CommonResult;
import com.macro.mall.common.dto.TrustedPaymentReferenceDto;
import com.macro.mall.portal.controller.InternalOrderPaymentController;
import com.macro.mall.portal.security.InternalServiceAuthenticator;
import com.macro.mall.portal.service.OrderPaymentService;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class InternalOrderPaymentControllerTest {
    @Mock
    private InternalServiceAuthenticator authenticator;
    @Mock
    private OrderPaymentService paymentService;

    @Test
    void authenticatesTheCallingServiceAndReturnsOnlyServerStoredPaymentData() {
        TrustedPaymentReference reference = new TrustedPaymentReference(
                42L, 7L, "MALL-42", PaymentProvider.ALIPAY, "ALI-9001", new BigDecimal("10.00"));
        when(paymentService.requireTrustedReference(42L, 7L)).thenReturn(reference);
        InternalOrderPaymentController controller =
                new InternalOrderPaymentController(authenticator, paymentService);

        CommonResult<TrustedPaymentReferenceDto> response =
                controller.getPaymentReference("service-token", 42L, 7L);

        verify(authenticator).requireValid("service-token");
        assertEquals(42L, response.getData().orderId());
        assertEquals("ALI-9001", response.getData().providerTradeNo());
        assertEquals(new BigDecimal("10.00"), response.getData().paidAmount());
    }
}
