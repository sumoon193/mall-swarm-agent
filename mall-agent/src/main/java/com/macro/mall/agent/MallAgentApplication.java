package com.macro.mall.agent;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.client.discovery.EnableDiscoveryClient;
import org.springframework.cloud.openfeign.EnableFeignClients;
import org.springframework.scheduling.annotation.EnableScheduling;

@EnableFeignClients
@EnableDiscoveryClient
@EnableScheduling
@SpringBootApplication(scanBasePackages = "com.macro.mall")
public class MallAgentApplication {
    public static void main(String[] args) {
        SpringApplication.run(MallAgentApplication.class, args);
    }
}
