package com.macro.mall.portal.controller;

import com.macro.mall.common.api.CommonResult;
import com.macro.mall.common.dto.TrustedPaymentReferenceDto;
import com.macro.mall.portal.payment.TrustedPaymentReference;
import com.macro.mall.portal.security.InternalServiceAuthenticator;
import com.macro.mall.portal.service.OrderPaymentService;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/orders")
public class InternalOrderPaymentController {
    public static final String INTERNAL_SERVICE_HEADER = "X-Internal-Service-Token";

    private final InternalServiceAuthenticator authenticator;
    private final OrderPaymentService paymentService;

    public InternalOrderPaymentController(
            InternalServiceAuthenticator authenticator,
            OrderPaymentService paymentService
    ) {
        this.authenticator = authenticator;
        this.paymentService = paymentService;
    }

    @GetMapping("/{orderId}/payment-reference")
    public CommonResult<TrustedPaymentReferenceDto> getPaymentReference(
            @RequestHeader(INTERNAL_SERVICE_HEADER) String serviceToken,
            @PathVariable Long orderId,
            @RequestParam Long memberId
    ) {
        authenticator.requireValid(serviceToken);
        TrustedPaymentReference reference = paymentService.requireTrustedReference(orderId, memberId);
        return CommonResult.success(new TrustedPaymentReferenceDto(
                reference.orderId(),
                reference.memberId(),
                reference.merchantOrderNo(),
                reference.provider().name(),
                reference.providerTradeNo(),
                reference.paidAmount()
        ));
    }
}
