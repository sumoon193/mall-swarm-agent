package com.macro.mall.agent.client;

import com.macro.mall.common.api.CommonResult;
import com.macro.mall.common.dto.TrustedPaymentReferenceDto;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestParam;

@FeignClient(name = "mall-portal", contextId = "portalOrderClient")
public interface PortalOrderClient {
    @GetMapping("/internal/orders/{orderId}/payment-reference")
    CommonResult<TrustedPaymentReferenceDto> getPaymentReference(
            @RequestHeader("X-Internal-Service-Token") String serviceToken,
            @PathVariable("orderId") Long orderId,
            @RequestParam("memberId") Long memberId
    );
}
