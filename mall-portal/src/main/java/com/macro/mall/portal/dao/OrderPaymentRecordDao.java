package com.macro.mall.portal.dao;

import com.macro.mall.portal.payment.OrderPaymentRecord;
import org.apache.ibatis.annotations.Param;

public interface OrderPaymentRecordDao {
    OrderPaymentRecord findByOrderIdAndProvider(
            @Param("orderId") Long orderId,
            @Param("provider") String provider
    );

    int insert(OrderPaymentRecord record);
}
