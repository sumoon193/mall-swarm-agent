package com.macro.mall.agent.refund;

import com.macro.mall.agent.client.PortalRefundClient;
import com.macro.mall.agent.proposal.RefundRequestedEvent;
import com.macro.mall.common.api.CommonResult;
import com.macro.mall.common.dto.RefundExecutionResultDto;
import com.macro.mall.common.dto.TrustedRefundCommandDto;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.List;

@ExtendWith(MockitoExtension.class)
class RefundExecutionServiceTest {
    @Mock
    private RefundLedgerRepository ledgerRepository;
    @Mock
    private PortalRefundClient portalRefundClient;

    private RefundExecutionService service;

    @BeforeEach
    void setUp() {
        service = new RefundExecutionService(ledgerRepository, portalRefundClient, "internal-token");
    }

    @Test
    void executesAClaimedRefundWithoutAcceptingAProviderTradeNumber() {
        RefundRequestedEvent event = event();
        when(ledgerRepository.claim(event, RefundFingerprint.of(event)))
                .thenReturn(RefundClaim.NEW);
        when(portalRefundClient.refund(any(), any()))
                .thenReturn(CommonResult.success(new RefundExecutionResultDto(
                        "refund-1", "SUCCEEDED", "ALI-REFUND-1")));

        RefundLedgerStatus status = service.execute(event);

        assertEquals(RefundLedgerStatus.SUCCEEDED, status);
        ArgumentCaptor<TrustedRefundCommandDto> command = ArgumentCaptor.forClass(TrustedRefundCommandDto.class);
        verify(portalRefundClient).refund(org.mockito.ArgumentMatchers.eq("internal-token"), command.capture());
        assertEquals(42L, command.getValue().orderId());
        assertEquals(7L, command.getValue().memberId());
        assertEquals(new BigDecimal("6.00"), command.getValue().amount());
        verify(ledgerRepository).markSucceeded(event.eventId(), "refund-1", "ALI-REFUND-1");
    }

    @Test
    void duplicateInboxMessageDoesNotRepeatTheRefund() {
        RefundRequestedEvent event = event();
        when(ledgerRepository.claim(event, RefundFingerprint.of(event)))
                .thenReturn(RefundClaim.DUPLICATE);
        when(ledgerRepository.status(event.eventId())).thenReturn(RefundLedgerStatus.SUCCEEDED);

        assertEquals(RefundLedgerStatus.SUCCEEDED, service.execute(event));

        verify(portalRefundClient, never()).refund(any(), any());
    }

    @Test
    void transportFailureBecomesUnknownWithoutBlindRetry() {
        RefundRequestedEvent event = event();
        when(ledgerRepository.claim(event, RefundFingerprint.of(event)))
                .thenReturn(RefundClaim.NEW);
        when(portalRefundClient.refund(any(), any())).thenThrow(new RuntimeException("timeout"));

        assertEquals(RefundLedgerStatus.UNKNOWN, service.execute(event));

        verify(ledgerRepository).markUnknown(event.eventId(), "RuntimeException");
    }

    @Test
    void fingerprintConflictIsRejectedBeforeExternalSideEffect() {
        RefundRequestedEvent event = event();
        when(ledgerRepository.claim(event, RefundFingerprint.of(event)))
                .thenReturn(RefundClaim.CONFLICT);

        assertThrows(RefundConflictException.class, () -> service.execute(event));

        verify(portalRefundClient, never()).refund(any(), any());
    }

    @Test
    void reconcilesUnknownLedgerByQueryingPortalWithoutRepeatingRefund() {
        RefundReconciliationCandidate candidate = new RefundReconciliationCandidate(
                "event-1", "refund:proposal-1:v2");
        when(ledgerRepository.findUnknown(20)).thenReturn(List.of(candidate));
        when(portalRefundClient.reconcile("internal-token", candidate.idempotencyKey()))
                .thenReturn(CommonResult.success(new RefundExecutionResultDto(
                        "refund-1", "SUCCEEDED", "refund:proposal-1:v2")));

        assertEquals(1, service.reconcileUnknown(20));

        verify(ledgerRepository).markSucceeded(
                candidate.eventId(), "refund-1", "refund:proposal-1:v2");
        verify(portalRefundClient, never()).refund(any(), any());
    }

    @Test
    void reconciliationTransportFailureKeepsLedgerUnknown() {
        RefundReconciliationCandidate candidate = new RefundReconciliationCandidate(
                "event-1", "refund:proposal-1:v2");
        when(ledgerRepository.findUnknown(20)).thenReturn(List.of(candidate));
        when(portalRefundClient.reconcile("internal-token", candidate.idempotencyKey()))
                .thenThrow(new RuntimeException("timeout"));

        assertEquals(1, service.reconcileUnknown(20));

        verify(ledgerRepository).markUnknown(candidate.eventId(), "RuntimeException");
        verify(portalRefundClient, never()).refund(any(), any());
    }

    private static RefundRequestedEvent event() {
        return new RefundRequestedEvent(
                "event-1", "proposal-1", 42L, 7L, "ALIPAY",
                new BigDecimal("6.00"), "refund:proposal-1:v2");
    }
}
