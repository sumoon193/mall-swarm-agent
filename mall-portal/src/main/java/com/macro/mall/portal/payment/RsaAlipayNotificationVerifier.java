package com.macro.mall.portal.payment;

import com.alipay.api.AlipayApiException;
import com.alipay.api.internal.util.AlipaySignature;
import com.macro.mall.portal.config.AlipayConfig;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

import java.util.Map;

@Slf4j
@Component
public class RsaAlipayNotificationVerifier implements AlipayNotificationVerifier {
    private final AlipayConfig config;

    public RsaAlipayNotificationVerifier(AlipayConfig config) {
        this.config = config;
    }

    @Override
    public boolean verify(Map<String, String> params) {
        try {
            return AlipaySignature.rsaCheckV1(
                    params,
                    config.getAlipayPublicKey(),
                    config.getCharset(),
                    config.getSignType()
            );
        } catch (AlipayApiException exception) {
            log.error("支付宝回调验签异常", exception);
            return false;
        }
    }
}
