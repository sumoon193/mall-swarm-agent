package com.macro.mall.search;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.config.YamlPropertiesFactoryBean;
import org.springframework.core.io.ClassPathResource;

import java.util.Properties;

import static org.assertj.core.api.Assertions.assertThat;

class MallSearchConfigurationTest {

    @Test
    void externalServiceEndpointsAndCredentialsAreConfigurable() {
        YamlPropertiesFactoryBean factory = new YamlPropertiesFactoryBean();
        factory.setResources(new ClassPathResource("application.yml"));
        Properties properties = factory.getObject();

        assertThat(properties).isNotNull();
        assertThat(properties.getProperty("spring.datasource.url"))
                .contains("${MALL_MYSQL_HOST:localhost}")
                .contains("${MALL_MYSQL_PORT:3306}")
                .contains("useSSL=${MALL_MYSQL_USE_SSL:false}")
                .contains("allowPublicKeyRetrieval=${MALL_MYSQL_ALLOW_PUBLIC_KEY_RETRIEVAL:false}");
        assertThat(properties.getProperty("spring.datasource.username"))
                .isEqualTo("${MALL_MYSQL_USERNAME:mall}");
        assertThat(properties.getProperty("spring.datasource.password"))
                .isEqualTo("${MALL_MYSQL_PASSWORD:}");
        assertThat(properties.getProperty("spring.elasticsearch.uris"))
                .isEqualTo("${MALL_ELASTICSEARCH_URI:http://localhost:9200}");
    }
}
