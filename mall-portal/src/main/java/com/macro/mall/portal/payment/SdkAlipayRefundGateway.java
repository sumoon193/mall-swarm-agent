package com.macro.mall.portal.payment;

import com.alibaba.fastjson.JSONObject;
import com.alipay.api.AlipayApiException;
import com.alipay.api.AlipayClient;
import com.alipay.api.request.AlipayTradeRefundRequest;
import com.alipay.api.request.AlipayTradeFastpayRefundQueryRequest;
import com.alipay.api.response.AlipayTradeFastpayRefundQueryResponse;
import com.alipay.api.response.AlipayTradeRefundResponse;
import org.springframework.stereotype.Component;

@Component
public class SdkAlipayRefundGateway implements AlipayRefundGateway {
    private final AlipayClient alipayClient;

    public SdkAlipayRefundGateway(AlipayClient alipayClient) {
        this.alipayClient = alipayClient;
    }

    @Override
    public ProviderRefundResult refund(ProviderRefundCommand command) {
        AlipayTradeRefundRequest request = new AlipayTradeRefundRequest();
        JSONObject content = new JSONObject();
        content.put("trade_no", command.providerTradeNo());
        content.put("refund_amount", command.amount().toPlainString());
        content.put("out_request_no", command.outRequestNo());
        request.setBizContent(content.toString());

        try {
            AlipayTradeRefundResponse response = alipayClient.execute(request);
            if (response != null
                    && "10000".equals(response.getCode())
                    && response.isSuccess()) {
                return new ProviderRefundResult(
                        PortalRefundStatus.SUCCEEDED, command.outRequestNo());
            }
            return new ProviderRefundResult(PortalRefundStatus.FAILED, null);
        } catch (AlipayApiException exception) {
            throw new IllegalStateException("Alipay refund result is uncertain", exception);
        }
    }

    @Override
    public ProviderRefundResult query(ProviderRefundQuery query) {
        AlipayTradeFastpayRefundQueryRequest request =
                new AlipayTradeFastpayRefundQueryRequest();
        JSONObject content = new JSONObject();
        content.put("trade_no", query.providerTradeNo());
        content.put("out_request_no", query.outRequestNo());
        request.setBizContent(content.toString());

        try {
            AlipayTradeFastpayRefundQueryResponse response = alipayClient.execute(request);
            if (response != null
                    && "10000".equals(response.getCode())
                    && response.isSuccess()
                    && "REFUND_SUCCESS".equals(response.getRefundStatus())) {
                return new ProviderRefundResult(
                        PortalRefundStatus.SUCCEEDED, query.outRequestNo());
            }
            return new ProviderRefundResult(PortalRefundStatus.UNKNOWN, null);
        } catch (AlipayApiException exception) {
            throw new IllegalStateException("Alipay refund query result is uncertain", exception);
        }
    }
}
