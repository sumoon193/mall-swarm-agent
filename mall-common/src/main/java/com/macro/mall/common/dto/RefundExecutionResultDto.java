package com.macro.mall.common.dto;

public record RefundExecutionResultDto(
        String refundId,
        String status,
        String providerRefundNo
) {
}
