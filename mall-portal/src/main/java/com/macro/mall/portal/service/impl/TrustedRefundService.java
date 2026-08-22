package com.macro.mall.portal.service.impl;

import com.macro.mall.common.dto.RefundExecutionResultDto;
import com.macro.mall.common.dto.TrustedRefundCommandDto;
import com.macro.mall.portal.payment.AlipayRefundGateway;
import com.macro.mall.portal.payment.PaymentConflictException;
import com.macro.mall.portal.payment.PaymentProvider;
import com.macro.mall.portal.payment.PaymentValidationException;
import com.macro.mall.portal.payment.PortalRefundClaim;
import com.macro.mall.portal.payment.PortalRefundFingerprint;
import com.macro.mall.portal.payment.PortalRefundLedgerRepository;
import com.macro.mall.portal.payment.PortalRefundStatus;
import com.macro.mall.portal.payment.ProviderRefundCommand;
import com.macro.mall.portal.payment.ProviderRefundResult;
import com.macro.mall.portal.payment.TrustedPaymentReference;
import com.macro.mall.portal.service.OrderPaymentService;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;

@Service
public class TrustedRefundService {
    private final OrderPaymentService paymentService;
    private final PortalRefundLedgerRepository ledgerRepository;
    private final AlipayRefundGateway refundGateway;

    public TrustedRefundService(
            OrderPaymentService paymentService,
            PortalRefundLedgerRepository ledgerRepository,
            AlipayRefundGateway refundGateway) {
        this.paymentService = paymentService;
        this.ledgerRepository = ledgerRepository;
        this.refundGateway = refundGateway;
    }

    public RefundExecutionResultDto execute(TrustedRefundCommandDto command) {
        validate(command);
        TrustedPaymentReference reference = paymentService.requireTrustedReference(
                command.orderId(), command.memberId());
        validateAgainstPayment(command, reference);

        String fingerprint = PortalRefundFingerprint.of(command, reference);
        String refundId = refundId(fingerprint);
        PortalRefundClaim claim = ledgerRepository.claim(
                refundId, command, reference, fingerprint);
        if (claim == PortalRefundClaim.CONFLICT) {
            throw new PaymentConflictException("Idempotency key was reused for another refund");
        }
        if (claim == PortalRefundClaim.DUPLICATE) {
            return ledgerRepository.getResult(command.idempotencyKey());
        }

        try {
            ProviderRefundResult providerResult = refundGateway.refund(
                    new ProviderRefundCommand(
                            reference.providerTradeNo(),
                            reference.merchantOrderNo(),
                            command.amount(),
                            command.idempotencyKey()));
            return persistResult(command.idempotencyKey(), refundId, providerResult);
        } catch (RuntimeException exception) {
            ledgerRepository.markUnknown(
                    command.idempotencyKey(), exception.getClass().getSimpleName());
            return new RefundExecutionResultDto(
                    refundId, PortalRefundStatus.UNKNOWN.name(), null);
        }
    }

    /**
     * Reconciliation is deliberately query-only. It uses the Portal ledger as
     * the source of provider identifiers and never replays the refund request.
     */
    public RefundExecutionResultDto reconcile(String idempotencyKey) {
        if (idempotencyKey == null || idempotencyKey.isBlank()) {
            throw new PaymentValidationException("Refund idempotency key is required");
        }
        com.macro.mall.portal.payment.PortalRefundRecord record =
                ledgerRepository.getRecord(idempotencyKey);
        if (record.status() != PortalRefundStatus.UNKNOWN) {
            return ledgerRepository.getResult(idempotencyKey);
        }

        try {
            ProviderRefundResult result = refundGateway.query(new com.macro.mall.portal.payment.ProviderRefundQuery(
                    record.providerTradeNo(),
                    record.merchantOrderNo(),
                    record.idempotencyKey()));
            if (result == null || result.status() == null) {
                ledgerRepository.markUnknown(idempotencyKey, "InvalidProviderQueryResponse");
                return new RefundExecutionResultDto(
                        record.refundId(), PortalRefundStatus.UNKNOWN.name(), null);
            }
            if (result.status() == PortalRefundStatus.SUCCEEDED) {
                ledgerRepository.markSucceeded(
                        idempotencyKey, record.refundId(), result.providerRefundNo());
            } else if (result.status() == PortalRefundStatus.FAILED) {
                ledgerRepository.markFailed(idempotencyKey, "ProviderQueryRejected");
            } else {
                ledgerRepository.markUnknown(idempotencyKey, "ProviderQueryInconclusive");
            }
            return ledgerRepository.getResult(idempotencyKey);
        } catch (RuntimeException exception) {
            ledgerRepository.markUnknown(
                    idempotencyKey, exception.getClass().getSimpleName());
            return new RefundExecutionResultDto(
                    record.refundId(), PortalRefundStatus.UNKNOWN.name(), null);
        }
    }

    private RefundExecutionResultDto persistResult(
            String idempotencyKey,
            String refundId,
            ProviderRefundResult result) {
        if (result == null || result.status() == null) {
            ledgerRepository.markUnknown(idempotencyKey, "InvalidProviderResponse");
            return new RefundExecutionResultDto(
                    refundId, PortalRefundStatus.UNKNOWN.name(), null);
        }
        if (result.status() == PortalRefundStatus.SUCCEEDED) {
            ledgerRepository.markSucceeded(
                    idempotencyKey, refundId, result.providerRefundNo());
        } else if (result.status() == PortalRefundStatus.FAILED) {
            ledgerRepository.markFailed(idempotencyKey, "ProviderRejected");
        } else {
            ledgerRepository.markUnknown(idempotencyKey, "ProviderUncertain");
        }
        return new RefundExecutionResultDto(
                refundId, result.status().name(), result.providerRefundNo());
    }

    private static void validate(TrustedRefundCommandDto command) {
        if (command == null
                || command.orderId() == null
                || command.memberId() == null
                || command.amount() == null
                || command.idempotencyKey() == null
                || command.idempotencyKey().isBlank()) {
            throw new PaymentValidationException("Refund command is incomplete");
        }
        if (command.amount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new PaymentValidationException("Refund amount must be positive");
        }
    }

    private static void validateAgainstPayment(
            TrustedRefundCommandDto command,
            TrustedPaymentReference reference) {
        if (reference == null
                || reference.provider() != PaymentProvider.ALIPAY
                || reference.providerTradeNo() == null
                || reference.providerTradeNo().isBlank()) {
            throw new PaymentValidationException("Trusted Alipay payment is unavailable");
        }
        if (command.amount().compareTo(reference.paidAmount()) > 0) {
            throw new PaymentValidationException("Refund amount exceeds trusted paid amount");
        }
    }

    private static String refundId(String fingerprint) {
        return "refund-" + fingerprint.substring(0, 24);
    }
}
