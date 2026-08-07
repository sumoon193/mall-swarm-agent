package com.macro.mall.portal.payment;

import com.macro.mall.common.dto.RefundExecutionResultDto;
import com.macro.mall.common.dto.TrustedRefundCommandDto;

public interface PortalRefundLedgerRepository {
    PortalRefundClaim claim(
            String refundId,
            TrustedRefundCommandDto command,
            TrustedPaymentReference paymentReference,
            String fingerprint);

    RefundExecutionResultDto getResult(String idempotencyKey);

    PortalRefundRecord getRecord(String idempotencyKey);

    void markSucceeded(String idempotencyKey, String refundId, String providerRefundNo);

    void markUnknown(String idempotencyKey, String reason);

    void markFailed(String idempotencyKey, String reason);
}
