package com.macro.mall.agent.refund;

import com.macro.mall.agent.client.PortalRefundClient;
import com.macro.mall.agent.proposal.RefundRequestedEvent;
import com.macro.mall.common.api.CommonResult;
import com.macro.mall.common.dto.RefundExecutionResultDto;
import com.macro.mall.common.dto.TrustedRefundCommandDto;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class RefundExecutionService {
    private final RefundLedgerRepository ledgerRepository;
    private final PortalRefundClient portalRefundClient;
    private final String internalServiceToken;

    public RefundExecutionService(
            RefundLedgerRepository ledgerRepository,
            PortalRefundClient portalRefundClient,
            @Value("${mall.internal-service-token:}") String internalServiceToken
    ) {
        this.ledgerRepository = ledgerRepository;
        this.portalRefundClient = portalRefundClient;
        this.internalServiceToken = internalServiceToken;
    }

    public RefundLedgerStatus execute(RefundRequestedEvent event) {
        RefundClaim claim = ledgerRepository.claim(event, RefundFingerprint.of(event));
        if (claim == RefundClaim.CONFLICT) {
            throw new RefundConflictException("refund idempotency key has a different fingerprint");
        }
        if (claim == RefundClaim.DUPLICATE) {
            return ledgerRepository.status(event.eventId());
        }

        TrustedRefundCommandDto command = new TrustedRefundCommandDto(
                event.orderId(),
                event.memberId(),
                event.refundAmount(),
                event.idempotencyKey()
        );
        try {
            CommonResult<RefundExecutionResultDto> response =
                    portalRefundClient.refund(internalServiceToken, command);
            RefundExecutionResultDto result = response == null ? null : response.getData();
            if (result == null || result.status() == null) {
                ledgerRepository.markUnknown(event.eventId(), "invalid portal response");
                return RefundLedgerStatus.UNKNOWN;
            }
            return applyResult(event.eventId(), result);
        } catch (RuntimeException exception) {
            ledgerRepository.markUnknown(event.eventId(), exception.getClass().getSimpleName());
            return RefundLedgerStatus.UNKNOWN;
        }
    }

    public int reconcileUnknown(int limit) {
        int processed = 0;
        for (RefundReconciliationCandidate candidate : ledgerRepository.findUnknown(limit)) {
            processed++;
            try {
                CommonResult<RefundExecutionResultDto> response = portalRefundClient.reconcile(
                        internalServiceToken, candidate.idempotencyKey());
                RefundExecutionResultDto result = response == null ? null : response.getData();
                if (result == null || result.status() == null) {
                    ledgerRepository.markUnknown(candidate.eventId(), "invalid portal response");
                    continue;
                }
                applyResult(candidate.eventId(), result);
            } catch (RuntimeException exception) {
                ledgerRepository.markUnknown(
                        candidate.eventId(), exception.getClass().getSimpleName());
            }
        }
        return processed;
    }

    private RefundLedgerStatus applyResult(String eventId, RefundExecutionResultDto result) {
        RefundLedgerStatus status;
        try {
            status = RefundLedgerStatus.valueOf(result.status());
        } catch (IllegalArgumentException exception) {
            ledgerRepository.markUnknown(eventId, "unknown portal status");
            return RefundLedgerStatus.UNKNOWN;
        }
        switch (status) {
            case SUCCEEDED -> ledgerRepository.markSucceeded(
                    eventId, result.refundId(), result.providerRefundNo());
            case UNKNOWN -> ledgerRepository.markUnknown(eventId, "portal reported unknown");
            case FAILED -> ledgerRepository.markFailed(eventId, "portal rejected refund");
            default -> {
                ledgerRepository.markUnknown(eventId, "non-terminal portal status");
                return RefundLedgerStatus.UNKNOWN;
            }
        }
        return status;
    }
}
