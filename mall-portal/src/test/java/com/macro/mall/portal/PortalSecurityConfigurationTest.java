package com.macro.mall.portal;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortalSecurityConfigurationTest {
    @Test
    void secretsComeFromEnvironmentAndActuatorDoesNotExposeValues() throws Exception {
        List<PropertySource<?>> sources = new YamlPropertySourceLoader().load(
                "portal", new ClassPathResource("application.yml"));
        PropertySource<?> source = sources.get(0);

        assertEquals("${MALL_JWT_SECRET:}", source.getProperty("sa-token.jwt-secret-key"));
        assertEquals("never", source.getProperty("management.endpoint.env.show-values"));
        assertEquals("never", source.getProperty("management.endpoint.configprops.show-values"));
        assertEquals("${MALL_INTERNAL_SERVICE_TOKEN:}",
                source.getProperty("mall.internal-service-token"));
        assertEquals("${ALIPAY_APP_ID:}", source.getProperty("alipay.app-id"));
        assertEquals("${ALIPAY_APP_PRIVATE_KEY:}",
                source.getProperty("alipay.app-private-key"));
        assertEquals("${ALIPAY_PUBLIC_KEY:}",
                source.getProperty("alipay.alipay-public-key"));
        assertEquals("${MALL_NACOS_SERVER:localhost:8848}",
                source.getProperty("spring.cloud.nacos.config.server-addr"));
        assertEquals("${MALL_NACOS_SERVER:localhost:8848}",
                source.getProperty("spring.cloud.nacos.discovery.server-addr"));
        String dataSourceUrl = source.getProperty("spring.datasource.url").toString();
        assertTrue(dataSourceUrl.contains("useSSL=${MALL_MYSQL_USE_SSL:false}"));
        assertTrue(dataSourceUrl.contains(
                "allowPublicKeyRetrieval=${MALL_MYSQL_ALLOW_PUBLIC_KEY_RETRIEVAL:false}"));
    }
}
