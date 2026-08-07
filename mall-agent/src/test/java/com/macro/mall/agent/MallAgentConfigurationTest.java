package com.macro.mall.agent;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MallAgentConfigurationTest {
    @Test
    void productionDependenciesAreConfiguredThroughEnvironmentVariables() throws Exception {
        ClassPathResource resource = new ClassPathResource("application.yml");
        assertTrue(resource.exists());
        List<PropertySource<?>> sources = new YamlPropertySourceLoader().load("agent", resource);
        PropertySource<?> source = sources.get(0);

        assertEquals("${MALL_AGENT_PORT:8088}", source.getProperty("server.port"));
        assertEquals("correlated", source.getProperty("spring.rabbitmq.publisher-confirm-type"));
        assertEquals(false, source.getProperty(
                "spring.rabbitmq.listener.simple.default-requeue-rejected"));
        assertEquals("${MALL_INTERNAL_SERVICE_TOKEN:}",
                source.getProperty("mall.internal-service-token"));
        assertEquals("${MALL_JWT_SECRET:}",
                source.getProperty("sa-token.jwt-secret-key"));
        String dataSourceUrl = source.getProperty("spring.datasource.url").toString();
        assertTrue(dataSourceUrl.contains("MALL_MYSQL_HOST"));
        assertTrue(dataSourceUrl.contains("useSSL=${MALL_MYSQL_USE_SSL:false}"));
        assertTrue(dataSourceUrl.contains(
                "allowPublicKeyRetrieval=${MALL_MYSQL_ALLOW_PUBLIC_KEY_RETRIEVAL:false}"));
        assertEquals("${MALL_REDIS_HOST:localhost}",
                source.getProperty("spring.data.redis.host"));
    }

    @Test
    void agentApplicationEnablesRecoverySchedulers() {
        assertTrue(MallAgentApplication.class.isAnnotationPresent(EnableScheduling.class));
    }

    @Test
    void rootBuildDoesNotSilentlySkipTests() throws Exception {
        java.nio.file.Path pom = java.nio.file.Path.of(
                System.getProperty("user.dir"), "..", "pom.xml").toAbsolutePath().normalize();
        String content = java.nio.file.Files.readString(pom);
        assertTrue(content.contains("<skipTests>false</skipTests>"),
                "root Maven build must execute tests by default");
    }
}
