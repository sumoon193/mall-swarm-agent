package com.macro.mall.portal.payment;

import com.macro.mall.common.dto.TrustedRefundCommandDto;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;

public final class PortalRefundFingerprint {
    private PortalRefundFingerprint() {
    }

    public static String of(
            TrustedRefundCommandDto command,
            TrustedPaymentReference paymentReference) {
        String canonical = command.orderId()
                + "|" + command.memberId()
                + "|" + command.amount().stripTrailingZeros().toPlainString()
                + "|" + command.idempotencyKey()
                + "|" + paymentReference.provider()
                + "|" + paymentReference.providerTradeNo();
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256")
                    .digest(canonical.getBytes(StandardCharsets.UTF_8));
            return java.util.HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is unavailable", exception);
        }
    }
}
