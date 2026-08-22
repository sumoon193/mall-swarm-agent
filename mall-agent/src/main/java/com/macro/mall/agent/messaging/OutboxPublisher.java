package com.macro.mall.agent.messaging;

import lombok.extern.slf4j.Slf4j;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Duration;
import java.util.concurrent.TimeUnit;

@Slf4j
@Component
public class OutboxPublisher {
    private static final int BATCH_SIZE = 20;

    private final OutboxRepository repository;
    private final RabbitTemplate rabbitTemplate;
    private final String exchange;
    private final String routingKey;
    private final Duration confirmTimeout;

    public OutboxPublisher(
            OutboxRepository repository,
            RabbitTemplate rabbitTemplate,
            @Value("${mall.messaging.exchange:mall.after-sale}") String exchange,
            @Value("${mall.messaging.refund-routing-key:refund.requested}") String routingKey,
            @Value("${mall.messaging.confirm-timeout:5s}") Duration confirmTimeout
    ) {
        this.repository = repository;
        this.rabbitTemplate = rabbitTemplate;
        this.exchange = exchange;
        this.routingKey = routingKey;
        this.confirmTimeout = confirmTimeout;
    }

    @Scheduled(fixedDelayString = "${mall.messaging.outbox-poll-delay:1000}")
    public void publishPending() {
        for (OutboxMessage message : repository.findPending(BATCH_SIZE)) {
            publishOne(message);
        }
    }

    private void publishOne(OutboxMessage message) {
        CorrelationData correlationData = new CorrelationData(message.id());
        try {
            rabbitTemplate.convertAndSend(exchange, routingKey, message.payload(), correlationData);
            CorrelationData.Confirm confirm = correlationData.getFuture()
                    .get(confirmTimeout.toMillis(), TimeUnit.MILLISECONDS);
            if (confirm.isAck()) {
                repository.markPublished(message.id());
            } else {
                repository.markRetry(message.id(), confirm.getReason());
            }
        } catch (Exception exception) {
            log.warn("Outbox 事件发布确认失败，eventId={}", message.id());
            repository.markRetry(message.id(), exception.getClass().getSimpleName());
        }
    }
}
