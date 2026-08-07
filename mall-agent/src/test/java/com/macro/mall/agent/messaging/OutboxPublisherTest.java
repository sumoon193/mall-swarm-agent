package com.macro.mall.agent.messaging;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;

import java.time.Duration;
import java.util.List;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class OutboxPublisherTest {
    @Mock
    private OutboxRepository repository;
    @Mock
    private RabbitTemplate rabbitTemplate;

    private OutboxPublisher publisher;

    @BeforeEach
    void setUp() {
        publisher = new OutboxPublisher(
                repository,
                rabbitTemplate,
                "mall.after-sale",
                "refund.requested",
                Duration.ofSeconds(1)
        );
    }

    @Test
    void marksOutboxPublishedOnlyAfterBrokerAck() {
        OutboxMessage message = new OutboxMessage("event-1", "{\"proposalId\":\"proposal-1\"}", 0);
        when(repository.findPending(20)).thenReturn(List.of(message));
        doAnswer(invocation -> {
            CorrelationData correlationData = invocation.getArgument(3);
            correlationData.getFuture().complete(new CorrelationData.Confirm(true, null));
            return null;
        }).when(rabbitTemplate).convertAndSend(
                eq("mall.after-sale"), eq("refund.requested"), eq(message.payload()), any(CorrelationData.class));

        publisher.publishPending();

        verify(repository).markPublished("event-1");
        verify(repository, never()).markRetry(eq("event-1"), any());
    }

    @Test
    void keepsOutboxPendingWhenBrokerNacks() {
        OutboxMessage message = new OutboxMessage("event-1", "{\"proposalId\":\"proposal-1\"}", 0);
        when(repository.findPending(20)).thenReturn(List.of(message));
        doAnswer(invocation -> {
            CorrelationData correlationData = invocation.getArgument(3);
            correlationData.getFuture().complete(new CorrelationData.Confirm(false, "exchange unavailable"));
            return null;
        }).when(rabbitTemplate).convertAndSend(
                eq("mall.after-sale"), eq("refund.requested"), eq(message.payload()), any(CorrelationData.class));

        publisher.publishPending();

        verify(repository).markRetry("event-1", "exchange unavailable");
        verify(repository, never()).markPublished("event-1");
    }
}
