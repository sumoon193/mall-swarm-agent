package com.macro.mall.config;

import com.aliyun.oss.OSSClient;
import com.macro.mall.controller.OssController;
import com.macro.mall.service.impl.OssServiceImpl;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;

import static org.assertj.core.api.Assertions.assertThat;

class ObjectStorageConfigurationTest {

    private final ApplicationContextRunner contextRunner = new ApplicationContextRunner()
            .withUserConfiguration(OssConfig.class, OssServiceImpl.class, OssController.class);

    @Test
    void minioModeDoesNotCreateAliyunOssBeans() {
        contextRunner
                .withPropertyValues("mall.storage.provider=minio")
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).doesNotHaveBean(OSSClient.class);
                    assertThat(context).doesNotHaveBean(OssServiceImpl.class);
                    assertThat(context).doesNotHaveBean(OssController.class);
                });
    }

    @Test
    void aliyunModeCreatesOssBeansOnlyWhenExplicitlySelected() {
        contextRunner
                .withPropertyValues(
                        "mall.storage.provider=aliyun",
                        "aliyun.oss.endpoint=oss-cn-test.aliyuncs.com",
                        "aliyun.oss.accessKeyId=test-access-key",
                        "aliyun.oss.accessKeySecret=test-secret-key",
                        "aliyun.oss.bucketName=test-bucket",
                        "aliyun.oss.policy.expire=300",
                        "aliyun.oss.maxSize=10",
                        "aliyun.oss.callback=http://localhost/callback",
                        "aliyun.oss.dir.prefix=mall/images/"
                )
                .run(context -> {
                    assertThat(context).hasNotFailed();
                    assertThat(context).hasSingleBean(OSSClient.class);
                    assertThat(context).hasSingleBean(OssServiceImpl.class);
                    assertThat(context).hasSingleBean(OssController.class);
                });
    }
}
