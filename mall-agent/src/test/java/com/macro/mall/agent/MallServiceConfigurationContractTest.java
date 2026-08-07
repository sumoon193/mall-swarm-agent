package com.macro.mall.agent;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class MallServiceConfigurationContractTest {

    private static final List<String> MODULES = List.of(
            "mall-demo",
            "mall-admin",
            "mall-search",
            "mall-portal",
            "mall-monitor",
            "mall-gateway",
            "mall-auth",
            "mall-agent"
    );

    @Test
    void checkedInApplicationConfigurationDoesNotExposeSecretsOrActuatorValues()
            throws IOException {
        for (String module : MODULES) {
            Path application = Path.of("..", module, "src", "main", "resources",
                    "application.yml").normalize();
            String content = Files.readString(application);
            assertThat(content)
                    .as(module)
                    .contains("${")
                    .doesNotContain("include: '*'")
                    .doesNotContain("show-values: always")
                    .doesNotContain("username: root")
                    .doesNotContain("password: root")
                    .doesNotContain("password: 123456")
                    .doesNotContain("jwt-secret-key: sa-secret-key123");
        }
    }

    @Test
    void nacosProfilesAndPayloadsUseRuntimeConfiguration() throws IOException {
        for (String module : MODULES.subList(0, 7)) {
            for (String profile : List.of("dev", "prod")) {
                Path resource = Path.of("..", module, "src", "main", "resources",
                        "application-" + profile + ".yml").normalize();
                if (!Files.isRegularFile(resource)) {
                    continue;
                }
                assertThat(Files.readString(resource))
                        .as(module + " " + profile)
                        .contains("MALL_NACOS_ADDR")
                        .doesNotContain("server-addr: localhost:8848")
                        .doesNotContain("server-addr: nacos-registry:8848");
            }
        }

        try (var files = Files.walk(Path.of("..", "config").normalize())) {
            for (Path file : files.filter(Files::isRegularFile)
                    .filter(path -> path.toString().endsWith(".yaml"))
                    .toList()) {
                assertThat(Files.readString(file))
                        .as(file.toString())
                        .doesNotContain("username: root")
                        .doesNotContain("password: root")
                        .doesNotContain("password: 123456")
                        .doesNotContain("accessKeyId: test")
                        .doesNotContain("accessKeySecret: test")
                        .doesNotContain("minioadmin")
                        .doesNotContain("your appId")
                        .doesNotContain("your alipayPublicKey")
                        .doesNotContain("your appPrivateKey")
                        .doesNotContain("http://192.168.");
            }
        }
    }

    @Test
    void gatewayDoesNotAllowAnonymousObjectUploadOrAllActuatorEndpoints()
            throws IOException {
        Path gateway = Path.of("..", "mall-gateway", "src", "main", "resources",
                "application.yml").normalize();
        String content = Files.readString(gateway);

        assertThat(content)
                .doesNotContain("/mall-admin/minio/upload")
                .doesNotContain("/actuator/**")
                .contains("/actuator/health");
    }

    @Test
    void demoBindsTransitiveRedisHealthDependencyToRuntimeEnvironment()
            throws IOException {
        Path demo = Path.of("..", "mall-demo", "src", "main", "resources",
                "application.yml").normalize();
        String content = Files.readString(demo);

        assertThat(content)
                .contains("MALL_REDIS_HOST")
                .contains("MALL_REDIS_PORT")
                .contains("MALL_REDIS_PASSWORD");
    }
}
