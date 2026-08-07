package com.macro.mall.portal.payment;

import java.util.Map;

@FunctionalInterface
public interface AlipayNotificationVerifier {
    boolean verify(Map<String, String> params);
}
