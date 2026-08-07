package com.macro.mall.agent.proposal;

import java.math.BigDecimal;

public record RefundPolicyDecision(
        boolean allowed,
        String policyId,
        String policyVersion,
        BigDecimal maximumRefundAmount
) {
}
