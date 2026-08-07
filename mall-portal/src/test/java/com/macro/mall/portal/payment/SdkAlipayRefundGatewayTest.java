package com.macro.mall.portal.payment;

import com.alibaba.fastjson.JSON;
import com.alibaba.fastjson.JSONObject;
import com.alipay.api.AlipayClient;
import com.alipay.api.request.AlipayTradeRefundRequest;
import com.alipay.api.request.AlipayTradeFastpayRefundQueryRequest;
import com.alipay.api.response.AlipayTradeRefundResponse;
import com.alipay.api.response.AlipayTradeFastpayRefundQueryResponse;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.math.BigDecimal;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class SdkAlipayRefundGatewayTest {
    @Mock
    private AlipayClient alipayClient;

    private SdkAlipayRefundGateway gateway;

    @BeforeEach
    void setUp() {
        gateway = new SdkAlipayRefundGateway(alipayClient);
    }

    @Test
    void sendsTrustedTradeNumberAmountAndIdempotencyKeyToAlipay() throws Exception {
        AlipayTradeRefundResponse response = new AlipayTradeRefundResponse();
        response.setCode("10000");
        response.setTradeNo("ALI-9001");
        when(alipayClient.execute(any(AlipayTradeRefundRequest.class))).thenReturn(response);

        ProviderRefundResult result = gateway.refund(new ProviderRefundCommand(
                "ALI-9001", "MALL-42", new BigDecimal("6.00"), "refund:proposal-1:v2"));

        ArgumentCaptor<AlipayTradeRefundRequest> requestCaptor =
                ArgumentCaptor.forClass(AlipayTradeRefundRequest.class);
        verify(alipayClient).execute(requestCaptor.capture());
        JSONObject content = JSON.parseObject(requestCaptor.getValue().getBizContent());
        assertEquals("ALI-9001", content.getString("trade_no"));
        assertEquals("6.00", content.getString("refund_amount"));
        assertEquals("refund:proposal-1:v2", content.getString("out_request_no"));
        assertEquals(PortalRefundStatus.SUCCEEDED, result.status());
        assertEquals("refund:proposal-1:v2", result.providerRefundNo());
    }

    @Test
    void mapsDeterministicProviderRejectionToFailed() throws Exception {
        AlipayTradeRefundResponse response = new AlipayTradeRefundResponse();
        response.setCode("40004");
        response.setSubMsg("refund amount invalid");
        when(alipayClient.execute(any(AlipayTradeRefundRequest.class))).thenReturn(response);

        ProviderRefundResult result = gateway.refund(new ProviderRefundCommand(
                "ALI-9001", "MALL-42", new BigDecimal("6.00"), "refund:proposal-1:v2"));

        assertEquals(PortalRefundStatus.FAILED, result.status());
    }

    @Test
    void queriesRefundByTrustedTradeNumberAndOriginalOutRequestNumber() throws Exception {
        AlipayTradeFastpayRefundQueryResponse response =
                new AlipayTradeFastpayRefundQueryResponse();
        response.setCode("10000");
        response.setRefundStatus("REFUND_SUCCESS");
        when(alipayClient.execute(any(AlipayTradeFastpayRefundQueryRequest.class)))
                .thenReturn(response);

        ProviderRefundResult result = gateway.query(new ProviderRefundQuery(
                "ALI-9001", "MALL-42", "refund:proposal-1:v2"));

        ArgumentCaptor<AlipayTradeFastpayRefundQueryRequest> requestCaptor =
                ArgumentCaptor.forClass(AlipayTradeFastpayRefundQueryRequest.class);
        verify(alipayClient).execute(requestCaptor.capture());
        JSONObject content = JSON.parseObject(requestCaptor.getValue().getBizContent());
        assertEquals("ALI-9001", content.getString("trade_no"));
        assertEquals("refund:proposal-1:v2", content.getString("out_request_no"));
        assertEquals(PortalRefundStatus.SUCCEEDED, result.status());
        assertEquals("refund:proposal-1:v2", result.providerRefundNo());
    }

    @Test
    void inconclusiveRefundQueryStaysUnknown() throws Exception {
        AlipayTradeFastpayRefundQueryResponse response =
                new AlipayTradeFastpayRefundQueryResponse();
        response.setCode("40004");
        when(alipayClient.execute(any(AlipayTradeFastpayRefundQueryRequest.class)))
                .thenReturn(response);

        ProviderRefundResult result = gateway.query(new ProviderRefundQuery(
                "ALI-9001", "MALL-42", "refund:proposal-1:v2"));

        assertEquals(PortalRefundStatus.UNKNOWN, result.status());
    }
}
