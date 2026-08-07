package com.macro.mall.agent.proposal;

import com.macro.mall.common.dto.TrustedPaymentReferenceDto;

import java.math.BigDecimal;

public interface RefundPolicy {
    RefundPolicyDecision evaluate(
            TrustedPaymentReferenceDto payment,
            BigDecimal requestedAmount,
            String reason
    );
}
