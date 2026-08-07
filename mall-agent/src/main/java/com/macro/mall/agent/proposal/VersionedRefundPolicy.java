package com.macro.mall.agent.proposal;

import com.macro.mall.common.dto.TrustedPaymentReferenceDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;

@Component
public class VersionedRefundPolicy implements RefundPolicy {
    private final String policyId;
    private final String policyVersion;
    private final int maximumReasonLength;

    public VersionedRefundPolicy(
            @Value("${mall.refund-policy.id:after-sale}") String policyId,
            @Value("${mall.refund-policy.version:2026.08}") String policyVersion,
            @Value("${mall.refund-policy.maximum-reason-length:500}") int maximumReasonLength
    ) {
        this.policyId = policyId;
        this.policyVersion = policyVersion;
        this.maximumReasonLength = maximumReasonLength;
    }

    @Override
    public RefundPolicyDecision evaluate(
            TrustedPaymentReferenceDto payment,
            BigDecimal requestedAmount,
            String reason
    ) {
        boolean validReason = reason != null && !reason.isBlank()
                && reason.length() <= maximumReasonLength;
        boolean validAmount = requestedAmount != null
                && requestedAmount.signum() > 0
                && requestedAmount.compareTo(payment.paidAmount()) <= 0;
        return new RefundPolicyDecision(
                validReason && validAmount,
                policyId,
                policyVersion,
                payment.paidAmount()
        );
    }
}
