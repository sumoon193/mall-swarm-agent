package com.macro.mall.agent.refund;

import com.macro.mall.agent.proposal.RefundRequestedEvent;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;

public record RefundFingerprint(String value) {
    public static RefundFingerprint of(RefundRequestedEvent event) {
        String canonical = String.join("|",
                event.proposalId(),
                event.orderId().toString(),
                event.memberId().toString(),
                event.refundAmount().stripTrailingZeros().toPlainString(),
                event.idempotencyKey()
        );
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8));
            return new RefundFingerprint(HexFormat.of().formatHex(digest));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
