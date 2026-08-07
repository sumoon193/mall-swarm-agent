package com.macro.mall;

import org.junit.jupiter.api.Test;
import org.springframework.boot.env.YamlPropertySourceLoader;
import org.springframework.core.env.PropertySource;
import org.springframework.core.io.ClassPathResource;

import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MallAdminConfigurationTest {

    @Test
    void productionDependenciesAndSecretsAreEnvironmentConfigured() throws Exception {
        List<PropertySource<?>> sources = new YamlPropertySourceLoader().load(
                "admin", new ClassPathResource("application.yml"));
        PropertySource<?> source = sources.get(0);

        assertThat(source.getProperty("spring.datasource.url").toString())
                .contains("MALL_MYSQL_HOST")
                .contains("MALL_MYSQL_ALLOW_PUBLIC_KEY_RETRIEVAL");
        assertThat(source.getProperty("spring.datasource.username"))
                .isEqualTo("${MALL_MYSQL_USERNAME:mall}");
        assertThat(source.getProperty("spring.datasource.password"))
                .isEqualTo("${MALL_MYSQL_PASSWORD:}");
        assertThat(source.getProperty("spring.data.redis.host"))
                .isEqualTo("${MALL_REDIS_HOST:localhost}");
        assertThat(source.getProperty("minio.endpoint"))
                .isEqualTo("${MALL_MINIO_ENDPOINT:http://localhost:9000}");
        assertThat(source.getProperty("minio.publicUrl"))
                .isEqualTo("${MALL_MINIO_PUBLIC_URL:${MALL_MINIO_ENDPOINT:http://localhost:9000}}");
        assertThat(source.getProperty("minio.accessKey"))
                .isEqualTo("${MALL_MINIO_ACCESS_KEY:}");
        assertThat(source.getProperty("minio.secretKey"))
                .isEqualTo("${MALL_MINIO_SECRET_KEY:}");
        assertThat(source.getProperty("mall.storage.provider"))
                .isEqualTo("${MALL_OBJECT_STORAGE_PROVIDER:minio}");
        assertThat(source.getProperty("sa-token.jwt-secret-key"))
                .isEqualTo("${MALL_ADMIN_JWT_SECRET:}");
        assertThat(source.getProperty("aliyun.oss.accessKeyId"))
                .isEqualTo("${ALIYUN_OSS_ACCESS_KEY_ID:}");
        assertThat(source.getProperty("aliyun.oss.accessKeySecret"))
                .isEqualTo("${ALIYUN_OSS_ACCESS_KEY_SECRET:}");
        assertThat(source.getProperty("management.endpoint.env.show-values"))
                .isEqualTo("never");
        assertThat(source.getProperty("management.endpoint.configprops.show-values"))
                .isEqualTo("never");
    }

    @Test
    void checkedInNacosConfigDoesNotContainLocalCredentials() throws Exception {
        Path config = Path.of("..", "config", "admin", "mall-admin-dev.yaml").normalize();
        String content = Files.readString(config);

        assertThat(content)
                .doesNotContain("username: root")
                .doesNotContain("password: root")
                .doesNotContain("accessKey: minioadmin")
                .doesNotContain("secretKey: minioadmin")
                .doesNotContain("accessKeyId: test")
                .doesNotContain("accessKeySecret: test")
                .doesNotContain("39.98.190.128")
                .doesNotContain("sa-secret-key123");
    }
}
