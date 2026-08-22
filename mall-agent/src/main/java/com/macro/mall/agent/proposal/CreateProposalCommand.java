package com.macro.mall.agent.proposal;

import java.math.BigDecimal;

public record CreateProposalCommand(
        Long orderId,
        BigDecimal requestedRefundAmount,
        String reason
) {
}
