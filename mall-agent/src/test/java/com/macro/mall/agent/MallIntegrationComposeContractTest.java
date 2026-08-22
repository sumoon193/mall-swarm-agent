package com.macro.mall.agent;

import org.junit.jupiter.api.Test;

import java.nio.file.Files;
import java.nio.file.Path;

import static org.junit.jupiter.api.Assertions.assertTrue;

class MallIntegrationComposeContractTest {
    @Test
    void integrationStackUsesProjectScopedServicesAndRealSchema() throws Exception {
        Path compose = Path.of("..", "deploy", "compose.integration.yml").normalize();
        assertTrue(Files.isRegularFile(compose));
        String content = Files.readString(compose);

        assertTrue(content.contains("33307:3306"));
        assertTrue(content.contains("5673:5672"));
        assertTrue(content.contains("8850:8848"));
        assertTrue(content.contains("27018:27017"));
        assertTrue(content.contains("19200:9200"));
        assertTrue(content.contains("19100:9000"));
        assertTrue(content.contains("image: redis:7.2.5"));
        assertTrue(content.contains("image: minio/minio:"));
        assertTrue(content.contains("mc anonymous set download local/mall"));
        assertTrue(content.contains("MALL_MINIO_PUBLIC_URL: http://127.0.0.1:19100"));
        assertTrue(content.contains("../document/sql/mall.sql:/docker-entrypoint-initdb.d/01-mall.sql:ro"));
        assertTrue(content.contains("../document/sql/mall-agent.sql:/docker-entrypoint-initdb.d/02-agent.sql:ro"));
        assertTrue(content.contains("healthcheck:"));

        Path elasticsearchImage = Path.of(
                "..", "deploy", "elasticsearch", "Dockerfile").normalize();
        assertTrue(Files.readString(elasticsearchImage).contains("analysis-ik/8.18.8"));

        Path liveSmoke = Path.of(
                "..", "scripts", "mall-swarm", "live_smoke.py").normalize();
        assertTrue(Files.isRegularFile(liveSmoke));
        String smokeContent = Files.readString(liveSmoke);
        assertTrue(smokeContent.contains("PASSED:"));
        assertTrue(smokeContent.contains("BLOCKED:"));

        for (String service : java.util.List.of(
                "mall-admin:",
                "mall-search:",
                "mall-demo:",
                "mall-portal:",
                "mall-agent:",
                "mall-monitor:",
                "mall-gateway:",
                "mall-auth:")) {
            assertTrue(content.contains(service), "missing service " + service);
        }
        for (String port : java.util.List.of(
                "18080:8080",
                "18081:8081",
                "18082:8082",
                "18085:8085",
                "18088:8088",
                "18101:8101",
                "18201:8201",
                "18401:8401")) {
            assertTrue(content.contains(port), "missing port " + port);
        }

        Path serviceImage = Path.of("..", "deploy", "Dockerfile.service").normalize();
        assertTrue(Files.isRegularFile(serviceImage));
        String serviceImageContent = Files.readString(serviceImage);
        assertTrue(serviceImageContent.contains("USER 10001"));
        assertTrue(serviceImageContent.contains("useradd --system --uid 10001"));
        assertTrue(serviceImageContent.contains("ENV HOME=/home/mall"));
        assertTrue(serviceImageContent.contains("HEALTHCHECK"));
        assertTrue(serviceImageContent.contains("--mount=type=cache,target=/root/.m2"));
        assertTrue(serviceImageContent.contains("-pl \"${MODULE}\" -am"));
        assertTrue(Files.isRegularFile(Path.of("..", ".dockerignore").normalize()));

        Path adminWeb = Path.of("..", "frontends", "mall-admin-web").normalize();
        Path appWeb = Path.of("..", "frontends", "mall-app-web").normalize();
        assertTrue(Files.isRegularFile(adminWeb.resolve("package.json")));
        assertTrue(Files.isRegularFile(adminWeb.resolve("LICENSE")));
        assertTrue(Files.isRegularFile(appWeb.resolve("package.json")));
        assertTrue(Files.isRegularFile(appWeb.resolve("LICENSE.txt")));
        assertTrue(content.contains("mall-admin-web:"));
        assertTrue(content.contains("mall-app-web:"));
        assertTrue(content.contains("mall-tests:"));
        assertTrue(content.contains("profiles: [\"tests\"]"));
        assertTrue(content.contains("image: maven:3.9.9-eclipse-temurin-17"));
        assertTrue(content.contains("- ..:/workspace"));
        assertTrue(content.contains("mvn -B -q test"));
        assertTrue(content.contains("18090:8080"));
        assertTrue(content.contains("18091:8080"));
        for (String frontend : java.util.List.of("mall-admin-web", "mall-app-web")) {
            Path frontendImage = Path.of(
                    "..", "deploy", "frontends", frontend, "Dockerfile").normalize();
            Path nginx = Path.of(
                    "..", "deploy", "frontends", frontend, "nginx.conf").normalize();
            assertTrue(Files.isRegularFile(frontendImage), "missing image for " + frontend);
            assertTrue(Files.isRegularFile(nginx), "missing nginx config for " + frontend);
            String frontendImageContent = Files.readString(frontendImage);
            assertTrue(frontendImageContent.contains("npm ci"));
            assertTrue(frontendImageContent.contains("FROM nginx:"));
            assertTrue(frontendImageContent.contains("USER 101"));
            assertTrue(frontendImageContent.contains("HEALTHCHECK"));
            assertTrue(Files.readString(nginx).contains("try_files $uri $uri/ /index.html"));
        }
        String upstreams = Files.readString(
                Path.of("..", "frontends", "upstreams.json").normalize());
        assertTrue(upstreams.contains("81fc17e5a19f452bd854b106a9d59fa1ed5c7eac"));
        assertTrue(upstreams.contains("b1eb3cde1d74fbf62e72195bafd9322c8149f4c8"));
    }
}
