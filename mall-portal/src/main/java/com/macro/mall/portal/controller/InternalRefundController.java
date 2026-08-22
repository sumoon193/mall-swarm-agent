package com.macro.mall.portal.controller;

import com.macro.mall.common.api.CommonResult;
import com.macro.mall.common.dto.RefundExecutionResultDto;
import com.macro.mall.common.dto.TrustedRefundCommandDto;
import com.macro.mall.portal.security.InternalServiceAuthenticator;
import com.macro.mall.portal.service.impl.TrustedRefundService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/internal/refunds")
public class InternalRefundController {
    public static final String INTERNAL_SERVICE_HEADER = "X-Internal-Service-Token";

    private final InternalServiceAuthenticator authenticator;
    private final TrustedRefundService refundService;

    public InternalRefundController(
            InternalServiceAuthenticator authenticator,
            TrustedRefundService refundService) {
        this.authenticator = authenticator;
        this.refundService = refundService;
    }

    @PostMapping
    public CommonResult<RefundExecutionResultDto> refund(
            @RequestHeader(INTERNAL_SERVICE_HEADER) String serviceToken,
            @RequestBody TrustedRefundCommandDto command) {
        authenticator.requireValid(serviceToken);
        return CommonResult.success(refundService.execute(command));
    }

    @GetMapping("/reconcile")
    public CommonResult<RefundExecutionResultDto> reconcile(
            @RequestHeader(INTERNAL_SERVICE_HEADER) String serviceToken,
            @RequestParam String idempotencyKey) {
        authenticator.requireValid(serviceToken);
        return CommonResult.success(refundService.reconcile(idempotencyKey));
    }
}
