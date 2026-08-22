package com.macro.mall.agent.client;

import org.junit.jupiter.api.Test;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;

import java.lang.reflect.Method;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;

class PortalOrderClientContractTest {

    @Test
    void bindsTheAgentToThePortalServiceInsteadOfASharedDatabase() throws Exception {
        FeignClient client = PortalOrderClient.class.getAnnotation(FeignClient.class);
        assertNotNull(client);
        assertEquals("mall-portal", client.name());

        Method method = PortalOrderClient.class
                .getMethod("getPaymentReference", String.class, Long.class, Long.class);
        GetMapping mapping = method.getAnnotation(GetMapping.class);
        assertNotNull(mapping);
        assertEquals("/internal/orders/{orderId}/payment-reference", mapping.value()[0]);
    }
}
