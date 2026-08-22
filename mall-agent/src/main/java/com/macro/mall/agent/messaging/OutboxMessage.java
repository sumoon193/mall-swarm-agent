package com.macro.mall.agent.messaging;

public record OutboxMessage(
        String id,
        String payload,
        int attempts
) {
}
