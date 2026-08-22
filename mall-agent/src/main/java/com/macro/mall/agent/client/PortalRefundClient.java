package com.macro.mall.agent.client;

import com.macro.mall.common.api.CommonResult;
import com.macro.mall.common.dto.RefundExecutionResultDto;
import com.macro.mall.common.dto.TrustedRefundCommandDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;

@FeignClient(name = "mall-portal", contextId = "portalRefundClient")
public interface PortalRefundClient {
    @PostMapping("/internal/refunds")
    CommonResult<RefundExecutionResultDto> refund(
            @RequestHeader("X-Internal-Service-Token") String serviceToken,
            @RequestBody TrustedRefundCommandDto command
    );

    @GetMapping("/internal/refunds/reconcile")
    CommonResult<RefundExecutionResultDto> reconcile(
            @RequestHeader("X-Internal-Service-Token") String serviceToken,
            @RequestParam("idempotencyKey") String idempotencyKey
    );
}
