package com.macro.mall.portal.payment;

import com.macro.mall.mapper.OmsOrderMapper;
import com.macro.mall.model.OmsOrder;
import com.macro.mall.portal.dao.OrderPaymentRecordDao;
import com.macro.mall.portal.service.OmsPortalOrderService;
import com.macro.mall.portal.service.impl.OrderPaymentServiceImpl;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OrderPaymentServiceImplTest {

    @Mock
    private OmsOrderMapper orderMapper;
    @Mock
    private OrderPaymentRecordDao paymentRecordDao;
    @Mock
    private OmsPortalOrderService portalOrderService;

    private OrderPaymentServiceImpl service;

    @BeforeEach
    void setUp() {
        service = new OrderPaymentServiceImpl(orderMapper, paymentRecordDao, portalOrderService);
    }

    @Test
    void recordsAValidatedAlipayTransactionBeforeAdvancingTheOrder() {
        OmsOrder order = paidOrder(42L, 7L, "MALL-42", "10.00", 0);
        when(orderMapper.selectByExample(any())).thenReturn(List.of(order));
        when(paymentRecordDao.findByOrderIdAndProvider(42L, PaymentProvider.ALIPAY.name()))
                .thenReturn(null);

        service.recordSuccessfulPayment(new PaymentNotification(
                PaymentProvider.ALIPAY,
                "MALL-42",
                "ALI-9001",
                new BigDecimal("10.00"),
                Instant.parse("2026-08-06T10:15:30Z")
        ));

        ArgumentCaptor<OrderPaymentRecord> record = ArgumentCaptor.forClass(OrderPaymentRecord.class);
        verify(paymentRecordDao).insert(record.capture());
        assertEquals(42L, record.getValue().orderId());
        assertEquals("ALI-9001", record.getValue().providerTradeNo());
        assertEquals(PaymentStatus.SUCCEEDED, record.getValue().status());
        verify(portalOrderService).paySuccessByOrderSn("MALL-42", 1);
    }

    @Test
    void rejectsCallbackWhenAmountDoesNotMatchTheTrustedOrder() {
        when(orderMapper.selectByExample(any()))
                .thenReturn(List.of(paidOrder(42L, 7L, "MALL-42", "10.00", 0)));

        assertThrows(PaymentValidationException.class, () -> service.recordSuccessfulPayment(
                new PaymentNotification(
                        PaymentProvider.ALIPAY,
                        "MALL-42",
                        "ALI-9001",
                        new BigDecimal("9.99"),
                        Instant.parse("2026-08-06T10:15:30Z")
                )
        ));

        verify(paymentRecordDao, never()).insert(any());
        verify(portalOrderService, never()).paySuccessByOrderSn(any(), any());
    }

    @Test
    void rejectsASecondProviderTransactionForTheSameOrder() {
        when(orderMapper.selectByExample(any()))
                .thenReturn(List.of(paidOrder(42L, 7L, "MALL-42", "10.00", 1)));
        when(paymentRecordDao.findByOrderIdAndProvider(42L, PaymentProvider.ALIPAY.name()))
                .thenReturn(new OrderPaymentRecord(
                        1L, 42L, "MALL-42", PaymentProvider.ALIPAY, "ALI-EXISTING",
                        new BigDecimal("10.00"), PaymentStatus.SUCCEEDED,
                        Instant.parse("2026-08-06T10:00:00Z")
                ));

        assertThrows(PaymentConflictException.class, () -> service.recordSuccessfulPayment(
                new PaymentNotification(
                        PaymentProvider.ALIPAY,
                        "MALL-42",
                        "ALI-DIFFERENT",
                        new BigDecimal("10.00"),
                        Instant.parse("2026-08-06T10:15:30Z")
                )
        ));

        verify(paymentRecordDao, never()).insert(any());
        verify(portalOrderService, never()).paySuccessByOrderSn(any(), any());
    }

    @Test
    void refusesToExposePaymentReferenceToAnotherMember() {
        when(orderMapper.selectByPrimaryKey(42L))
                .thenReturn(paidOrder(42L, 7L, "MALL-42", "10.00", 1));

        assertThrows(OrderAccessDeniedException.class,
                () -> service.requireTrustedReference(42L, 8L));

        verify(paymentRecordDao, never()).findByOrderIdAndProvider(any(), any());
    }

    private static OmsOrder paidOrder(long id, long memberId, String orderSn, String payAmount, int status) {
        OmsOrder order = new OmsOrder();
        order.setId(id);
        order.setMemberId(memberId);
        order.setOrderSn(orderSn);
        order.setPayAmount(new BigDecimal(payAmount));
        order.setStatus(status);
        order.setDeleteStatus(0);
        return order;
    }
}
