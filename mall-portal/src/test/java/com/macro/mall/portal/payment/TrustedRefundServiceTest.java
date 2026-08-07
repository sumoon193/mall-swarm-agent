package com.macro.mall.portal.payment;

import com.macro.mall.common.dto.RefundExecutionResultDto;
import com.macro.mall.common.dto.TrustedRefundCommandDto;
import com.macro.mall.portal.service.OrderPaymentService;
import com.macro.mall.portal.service.impl.TrustedRefundService;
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

@ExtendWith(MockitoExtension.class)
class TrustedRefundServiceTest {
    @Mock
    private OrderPaymentService paymentService;
    @Mock
    private PortalRefundLedgerRepository ledgerRepository;
    @Mock
    private AlipayRefundGateway refundGateway;

    private TrustedRefundService service;

    @BeforeEach
    void setUp() {
        service = new TrustedRefundService(paymentService, ledgerRepository, refundGateway);
    }

    @Test
    void resolvesProviderTransactionFromTrustedOrderBeforeRefunding() {
        TrustedRefundCommandDto command = command("6.00");
        when(paymentService.requireTrustedReference(42L, 7L)).thenReturn(reference());
        when(ledgerRepository.claim(any(), any(), any(), any()))
                .thenReturn(PortalRefundClaim.NEW);
        when(refundGateway.refund(any())).thenReturn(
                new ProviderRefundResult(PortalRefundStatus.SUCCEEDED, "ALI-REFUND-1"));

        RefundExecutionResultDto result = service.execute(command);

        ArgumentCaptor<ProviderRefundCommand> gatewayCommand =
                ArgumentCaptor.forClass(ProviderRefundCommand.class);
        verify(refundGateway).refund(gatewayCommand.capture());
        assertEquals("ALI-9001", gatewayCommand.getValue().providerTradeNo());
        assertEquals("refund:proposal-1:v2", gatewayCommand.getValue().outRequestNo());
        assertEquals("SUCCEEDED", result.status());
        verify(ledgerRepository).markSucceeded(
                "refund:proposal-1:v2", result.refundId(), "ALI-REFUND-1");
    }

    @Test
    void rejectsRefundAboveTrustedPaidAmount() {
        when(paymentService.requireTrustedReference(42L, 7L)).thenReturn(reference());

        assertThrows(PaymentValidationException.class,
                () -> service.execute(command("10.01")));

        verify(refundGateway, never()).refund(any());
    }

    @Test
    void duplicateCommandReturnsStoredResultWithoutCallingAlipay() {
        TrustedRefundCommandDto command = command("6.00");
        when(paymentService.requireTrustedReference(42L, 7L)).thenReturn(reference());
        when(ledgerRepository.claim(any(), any(), any(), any()))
                .thenReturn(PortalRefundClaim.DUPLICATE);
        when(ledgerRepository.getResult(command.idempotencyKey()))
                .thenReturn(new RefundExecutionResultDto("refund-1", "SUCCEEDED", "ALI-REFUND-1"));

        assertEquals("SUCCEEDED", service.execute(command).status());

        verify(refundGateway, never()).refund(any());
    }

    @Test
    void uncertainAlipayFailureIsPersistedAsUnknown() {
        TrustedRefundCommandDto command = command("6.00");
        when(paymentService.requireTrustedReference(42L, 7L)).thenReturn(reference());
        when(ledgerRepository.claim(any(), any(), any(), any()))
                .thenReturn(PortalRefundClaim.NEW);
        when(refundGateway.refund(any())).thenThrow(new RuntimeException("timeout"));

        RefundExecutionResultDto result = service.execute(command);

        assertEquals("UNKNOWN", result.status());
        verify(ledgerRepository).markUnknown(command.idempotencyKey(), "RuntimeException");
    }

    @Test
    void reconcilesUnknownRefundUsingOnlyTrustedLedgerReference() {
        PortalRefundRecord record = new PortalRefundRecord(
                "refund-1", "refund:proposal-1:v2", "MALL-42",
                "ALI-9001", PortalRefundStatus.UNKNOWN);
        when(ledgerRepository.getRecord(record.idempotencyKey())).thenReturn(record);
        when(refundGateway.query(any())).thenReturn(
                new ProviderRefundResult(PortalRefundStatus.SUCCEEDED, "refund:proposal-1:v2"));
        when(ledgerRepository.getResult(record.idempotencyKey())).thenReturn(
                new RefundExecutionResultDto("refund-1", "SUCCEEDED", "refund:proposal-1:v2"));

        RefundExecutionResultDto result = service.reconcile(record.idempotencyKey());

        ArgumentCaptor<ProviderRefundQuery> query =
                ArgumentCaptor.forClass(ProviderRefundQuery.class);
        verify(refundGateway).query(query.capture());
        assertEquals("ALI-9001", query.getValue().providerTradeNo());
        assertEquals("refund:proposal-1:v2", query.getValue().outRequestNo());
        verify(refundGateway, never()).refund(any());
        verify(ledgerRepository).markSucceeded(
                record.idempotencyKey(), record.refundId(), "refund:proposal-1:v2");
        assertEquals("SUCCEEDED", result.status());
    }

    @Test
    void terminalRefundIsReturnedWithoutCallingProviderAgain() {
        PortalRefundRecord record = new PortalRefundRecord(
                "refund-1", "refund:proposal-1:v2", "MALL-42",
                "ALI-9001", PortalRefundStatus.SUCCEEDED);
        when(ledgerRepository.getRecord(record.idempotencyKey())).thenReturn(record);
        when(ledgerRepository.getResult(record.idempotencyKey())).thenReturn(
                new RefundExecutionResultDto("refund-1", "SUCCEEDED", "refund:proposal-1:v2"));

        assertEquals("SUCCEEDED", service.reconcile(record.idempotencyKey()).status());

        verify(refundGateway, never()).query(any());
        verify(refundGateway, never()).refund(any());
    }

    private static TrustedRefundCommandDto command(String amount) {
        return new TrustedRefundCommandDto(
                42L, 7L, new BigDecimal(amount), "refund:proposal-1:v2");
    }

    private static TrustedPaymentReference reference() {
        return new TrustedPaymentReference(
                42L, 7L, "MALL-42", PaymentProvider.ALIPAY,
                "ALI-9001", new BigDecimal("10.00"));
    }
}
