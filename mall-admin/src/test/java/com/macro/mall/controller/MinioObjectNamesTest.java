package com.macro.mall.controller;

import org.junit.jupiter.api.Test;

import java.time.LocalDate;

import static org.assertj.core.api.Assertions.assertThat;

class MinioObjectNamesTest {

    @Test
    void ignoresClientPathAndUsesServerGeneratedIdentity() {
        String objectName = MinioObjectNames.create(
                "..\\..\\private/report.PNG",
                LocalDate.of(2026, 8, 7),
                "0123456789abcdef"
        );

        assertThat(objectName).isEqualTo("20260807/0123456789abcdef.png");
        assertThat(objectName).doesNotContain("..", "private", "report");
    }

    @Test
    void dropsUnsafeOrOversizedExtensions() {
        assertThat(MinioObjectNames.create(
                "payload.verylongextension",
                LocalDate.of(2026, 8, 7),
                "abcdef"
        )).isEqualTo("20260807/abcdef");
        assertThat(MinioObjectNames.create(
                "payload.jp*g",
                LocalDate.of(2026, 8, 7),
                "fedcba"
        )).isEqualTo("20260807/fedcba");
    }
}
