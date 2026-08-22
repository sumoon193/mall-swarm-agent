package com.macro.mall.portal.service.impl;

import com.macro.mall.mapper.OmsOrderMapper;
import com.macro.mall.model.OmsOrder;
import com.macro.mall.model.OmsOrderExample;
import com.macro.mall.portal.dao.OrderPaymentRecordDao;
import com.macro.mall.portal.payment.OrderAccessDeniedException;
import com.macro.mall.portal.payment.OrderPaymentRecord;
import com.macro.mall.portal.payment.PaymentConflictException;
import com.macro.mall.portal.payment.PaymentNotification;
import com.macro.mall.portal.payment.PaymentStatus;
import com.macro.mall.portal.payment.PaymentValidationException;
import com.macro.mall.portal.payment.TrustedPaymentReference;
import com.macro.mall.portal.service.OmsPortalOrderService;
import com.macro.mall.portal.service.OrderPaymentService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Objects;

@Service
public class OrderPaymentServiceImpl implements OrderPaymentService {
    private final OmsOrderMapper orderMapper;
    private final OrderPaymentRecordDao paymentRecordDao;
    private final OmsPortalOrderService portalOrderService;

    public OrderPaymentServiceImpl(
            OmsOrderMapper orderMapper,
            OrderPaymentRecordDao paymentRecordDao,
            OmsPortalOrderService portalOrderService
    ) {
        this.orderMapper = orderMapper;
        this.paymentRecordDao = paymentRecordDao;
        this.portalOrderService = portalOrderService;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public OrderPaymentRecord recordSuccessfulPayment(PaymentNotification notification) {
        validateNotification(notification);
        OmsOrder order = requireOrderByMerchantNumber(notification.merchantOrderNo());
        validateOrderForPayment(order, notification);

        OrderPaymentRecord existing = paymentRecordDao.findByOrderIdAndProvider(
                order.getId(), notification.provider().name());
        if (existing != null) {
            if (existing.providerTradeNo().equals(notification.providerTradeNo())
                    && existing.amount().compareTo(notification.totalAmount()) == 0
                    && existing.status() == PaymentStatus.SUCCEEDED) {
                return existing;
            }
            throw new PaymentConflictException("order is already bound to another provider transaction");
        }

        OrderPaymentRecord record = new OrderPaymentRecord(
                null,
                order.getId(),
                order.getOrderSn(),
                notification.provider(),
                notification.providerTradeNo(),
                notification.totalAmount(),
                PaymentStatus.SUCCEEDED,
                notification.paidAt()
        );
        paymentRecordDao.insert(record);
        portalOrderService.paySuccessByOrderSn(order.getOrderSn(), 1);
        return record;
    }

    @Override
    @Transactional(readOnly = true)
    public TrustedPaymentReference requireTrustedReference(Long orderId, Long memberId) {
        OmsOrder order = orderMapper.selectByPrimaryKey(orderId);
        if (order == null || !Objects.equals(order.getMemberId(), memberId)
                || !Objects.equals(order.getDeleteStatus(), 0)) {
            throw new OrderAccessDeniedException("order does not belong to the authenticated member");
        }
        OrderPaymentRecord record = paymentRecordDao.findByOrderIdAndProvider(
                orderId, com.macro.mall.portal.payment.PaymentProvider.ALIPAY.name());
        if (record == null || record.status() != PaymentStatus.SUCCEEDED) {
            throw new PaymentValidationException("successful payment reference is unavailable");
        }
        return new TrustedPaymentReference(
                order.getId(),
                order.getMemberId(),
                order.getOrderSn(),
                record.provider(),
                record.providerTradeNo(),
                record.amount()
        );
    }

    private OmsOrder requireOrderByMerchantNumber(String merchantOrderNo) {
        OmsOrderExample example = new OmsOrderExample();
        example.createCriteria()
                .andOrderSnEqualTo(merchantOrderNo)
                .andDeleteStatusEqualTo(0);
        List<OmsOrder> orders = orderMapper.selectByExample(example);
        if (orders.size() != 1) {
            throw new PaymentValidationException("merchant order number must resolve to one order");
        }
        return orders.get(0);
    }

    private static void validateNotification(PaymentNotification notification) {
        if (notification == null || notification.provider() == null
                || notification.merchantOrderNo() == null || notification.merchantOrderNo().isBlank()
                || notification.providerTradeNo() == null || notification.providerTradeNo().isBlank()
                || notification.totalAmount() == null || notification.totalAmount().signum() <= 0
                || notification.paidAt() == null) {
            throw new PaymentValidationException("payment notification is incomplete");
        }
    }

    private static void validateOrderForPayment(OmsOrder order, PaymentNotification notification) {
        if (order.getPayAmount() == null
                || order.getPayAmount().compareTo(notification.totalAmount()) != 0) {
            throw new PaymentValidationException("payment amount does not match order amount");
        }
        if (!Objects.equals(order.getStatus(), 0) && !Objects.equals(order.getStatus(), 1)) {
            throw new PaymentValidationException("order is not payable");
        }
    }
}
