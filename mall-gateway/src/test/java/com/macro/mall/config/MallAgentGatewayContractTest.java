package com.macro.mall.config;

import cn.dev33.satoken.exception.NotLoginException;
import cn.dev33.satoken.exception.NotPermissionException;
import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;

class MallAgentGatewayContractTest {
    @Test
    void routesMallAgentThroughGateway() throws IOException {
        List<PropertySource<?>> sources = new YamlPropertySourceLoader().load(
                "gateway", new ClassPathResource("application.yml"));
        PropertySource<?> source = sources.get(0);

        assertTrue(hasRoute(source, "mall-agent", "lb://mall-agent", "Path=/mall-agent/**"));
    }

    @Test
    void requiresMemberLoginForMallAgentRoutes() {
        assertTrue(SaTokenConfig.requiresMemberLogin("/mall-agent/api/after-sale/proposals"));
        assertTrue(SaTokenConfig.requiresMemberLogin("/mall-portal/member/readHistory/list"));
    }

    @Test
    void authenticationFailuresUseRealHttpStatusCodes() {
        assertEquals(401, SaTokenConfig.statusCodeFor(
                mock(NotLoginException.class)));
        assertEquals(403, SaTokenConfig.statusCodeFor(
                mock(NotPermissionException.class)));
        assertEquals(500, SaTokenConfig.statusCodeFor(new IllegalStateException("failed")));
    }

    private static boolean hasRoute(
            PropertySource<?> source,
            String expectedId,
            String expectedUri,
            String expectedPredicate) {
        for (int index = 0; index < 20; index++) {
            String prefix = "spring.cloud.gateway.server.webflux.routes[" + index + "]";
            Object id = source.getProperty(prefix + ".id");
            if (expectedId.equals(id)) {
                assertEquals(expectedUri, source.getProperty(prefix + ".uri"));
                assertEquals(expectedPredicate, source.getProperty(prefix + ".predicates[0]"));
                return true;
            }
        }
        return false;
    }
}
