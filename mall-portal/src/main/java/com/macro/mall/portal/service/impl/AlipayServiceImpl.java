package com.macro.mall.portal.service.impl;

import cn.hutool.core.util.StrUtil;
import com.alibaba.fastjson.JSONObject;
import com.alipay.api.AlipayApiException;
import com.alipay.api.AlipayClient;
import com.alipay.api.request.AlipayTradePagePayRequest;
import com.alipay.api.request.AlipayTradeQueryRequest;
import com.alipay.api.request.AlipayTradeWapPayRequest;
import com.alipay.api.response.AlipayTradeQueryResponse;
import com.macro.mall.portal.config.AlipayConfig;
import com.macro.mall.portal.domain.AliPayParam;
import com.macro.mall.portal.payment.AlipayNotificationVerifier;
import com.macro.mall.portal.payment.PaymentNotification;
import com.macro.mall.portal.payment.PaymentProvider;
import com.macro.mall.portal.service.AlipayService;
import com.macro.mall.portal.service.OrderPaymentService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.util.Map;

/**
 * @auther macrozheng
 * @description 支付宝支付Service实现类
 * @date 2023/9/8
 * @github https://github.com/macrozheng
 */
@Slf4j
@Service
public class AlipayServiceImpl implements AlipayService {
    private static final DateTimeFormatter ALIPAY_DATE_TIME =
            DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final ZoneId ALIPAY_ZONE = ZoneId.of("Asia/Shanghai");

    private final AlipayConfig alipayConfig;
    private final AlipayClient alipayClient;
    private final AlipayNotificationVerifier notificationVerifier;
    private final OrderPaymentService orderPaymentService;

    public AlipayServiceImpl(
            AlipayConfig alipayConfig,
            AlipayClient alipayClient,
            AlipayNotificationVerifier notificationVerifier,
            OrderPaymentService orderPaymentService
    ) {
        this.alipayConfig = alipayConfig;
        this.alipayClient = alipayClient;
        this.notificationVerifier = notificationVerifier;
        this.orderPaymentService = orderPaymentService;
    }
    @Override
    public String pay(AliPayParam aliPayParam) {
        AlipayTradePagePayRequest request = new AlipayTradePagePayRequest();
        if(StrUtil.isNotEmpty(alipayConfig.getNotifyUrl())){
            //异步接收地址，公网可访问
            request.setNotifyUrl(alipayConfig.getNotifyUrl());
        }
        if(StrUtil.isNotEmpty(alipayConfig.getReturnUrl())){
            //同步跳转地址
            request.setReturnUrl(alipayConfig.getReturnUrl());
        }
        //******必传参数******
        JSONObject bizContent = new JSONObject();
        //商户订单号，商家自定义，保持唯一性
        bizContent.put("out_trade_no", aliPayParam.getOutTradeNo());
        //支付金额，最小值0.01元
        bizContent.put("total_amount", aliPayParam.getTotalAmount());
        //订单标题，不可使用特殊符号
        bizContent.put("subject", aliPayParam.getSubject());
        //电脑网站支付场景固定传值FAST_INSTANT_TRADE_PAY
        bizContent.put("product_code", "FAST_INSTANT_TRADE_PAY");
        request.setBizContent(bizContent.toString());
        String formHtml = null;
        try {
            formHtml = alipayClient.pageExecute(request).getBody();
        } catch (AlipayApiException e) {
            e.printStackTrace();
        }
        return formHtml;
    }

    @Override
    public String notify(Map<String, String> params) {
        if (!notificationVerifier.verify(params)) {
            log.warn("支付宝回调验签失败");
            return "failure";
        }
        if (!alipayConfig.getAppId().equals(params.get("app_id"))) {
            log.warn("支付宝回调 app_id 不匹配");
            return "failure";
        }
        if (StrUtil.isNotBlank(alipayConfig.getSellerId())
                && !alipayConfig.getSellerId().equals(params.get("seller_id"))) {
            log.warn("支付宝回调 seller_id 不匹配");
            return "failure";
        }
        if (!"TRADE_SUCCESS".equals(params.get("trade_status"))) {
            log.warn("支付宝交易未成功，trade_status:{}", params.get("trade_status"));
            return "failure";
        }
        try {
            PaymentNotification notification = new PaymentNotification(
                    PaymentProvider.ALIPAY,
                    requireCallbackValue(params, "out_trade_no"),
                    requireCallbackValue(params, "trade_no"),
                    new BigDecimal(requireCallbackValue(params, "total_amount")),
                    parseAlipayInstant(requireCallbackValue(params, "gmt_payment"))
            );
            orderPaymentService.recordSuccessfulPayment(notification);
            return "success";
        } catch (RuntimeException exception) {
            log.error("支付宝回调业务校验失败", exception);
            return "failure";
        }
    }

    @Override
    public String query(String outTradeNo, String tradeNo) {
        AlipayTradeQueryRequest request = new AlipayTradeQueryRequest();
        //******必传参数******
        JSONObject bizContent = new JSONObject();
        //设置查询参数，out_trade_no和trade_no至少传一个
        if(StrUtil.isNotEmpty(outTradeNo)){
            bizContent.put("out_trade_no",outTradeNo);
        }
        if(StrUtil.isNotEmpty(tradeNo)){
            bizContent.put("trade_no",tradeNo);
        }
        //交易结算信息: trade_settle_info
        String[] queryOptions = {"trade_settle_info"};
        bizContent.put("query_options", queryOptions);
        request.setBizContent(bizContent.toString());
        AlipayTradeQueryResponse response = null;
        try {
            response = alipayClient.execute(request);
        } catch (AlipayApiException e) {
            log.error("查询支付宝账单异常！",e);
        }
        if(response != null && response.isSuccess()){
            log.info("查询支付宝账单成功！");
            if("TRADE_SUCCESS".equals(response.getTradeStatus())
                    && response.getTradeNo() != null
                    && response.getTotalAmount() != null
                    && response.getSendPayDate() != null){
                orderPaymentService.recordSuccessfulPayment(new PaymentNotification(
                        PaymentProvider.ALIPAY,
                        response.getOutTradeNo(),
                        response.getTradeNo(),
                        new BigDecimal(response.getTotalAmount()),
                        response.getSendPayDate().toInstant()
                ));
            }
        } else {
            log.error("查询支付宝账单失败！");
        }
        //交易状态：WAIT_BUYER_PAY（交易创建，等待买家付款）、TRADE_CLOSED（未付款交易超时关闭，或支付完成后全额退款）、TRADE_SUCCESS（交易支付成功）、TRADE_FINISHED（交易结束，不可退款）
        return response == null ? "QUERY_FAILED" : response.getTradeStatus();
    }

    @Override
    public String webPay(AliPayParam aliPayParam) {
        AlipayTradeWapPayRequest request = new AlipayTradeWapPayRequest ();
        if(StrUtil.isNotEmpty(alipayConfig.getNotifyUrl())){
            //异步接收地址，公网可访问
            request.setNotifyUrl(alipayConfig.getNotifyUrl());
        }
        if(StrUtil.isNotEmpty(alipayConfig.getReturnUrl())){
            //同步跳转地址
            request.setReturnUrl(alipayConfig.getReturnUrl());
        }
        //******必传参数******
        JSONObject bizContent = new JSONObject();
        //商户订单号，商家自定义，保持唯一性
        bizContent.put("out_trade_no", aliPayParam.getOutTradeNo());
        //支付金额，最小值0.01元
        bizContent.put("total_amount", aliPayParam.getTotalAmount());
        //订单标题，不可使用特殊符号
        bizContent.put("subject", aliPayParam.getSubject());
        //手机网站支付默认传值FAST_INSTANT_TRADE_PAY
        bizContent.put("product_code", "QUICK_WAP_WAY");
        request.setBizContent(bizContent.toString());
        String formHtml = null;
        try {
            formHtml = alipayClient.pageExecute(request).getBody();
        } catch (AlipayApiException e) {
            e.printStackTrace();
        }
        return formHtml;
    }

    private static String requireCallbackValue(Map<String, String> params, String name) {
        String value = params.get(name);
        if (value == null || value.isBlank()) {
            throw new IllegalArgumentException("missing callback field: " + name);
        }
        return value;
    }

    private static Instant parseAlipayInstant(String value) {
        return LocalDateTime.parse(value, ALIPAY_DATE_TIME)
                .atZone(ALIPAY_ZONE)
                .toInstant();
    }
}
