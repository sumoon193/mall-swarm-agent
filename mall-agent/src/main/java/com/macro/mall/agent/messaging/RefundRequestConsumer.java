package com.macro.mall.agent.messaging;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.macro.mall.agent.proposal.RefundRequestedEvent;
import com.macro.mall.agent.refund.RefundConflictException;
import com.macro.mall.agent.refund.RefundExecutionService;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.stereotype.Component;

@Component
public class RefundRequestConsumer {
    private final ObjectMapper objectMapper;
    private final RefundExecutionService refundExecutionService;

    public RefundRequestConsumer(
            ObjectMapper objectMapper,
            RefundExecutionService refundExecutionService
    ) {
        this.objectMapper = objectMapper;
        this.refundExecutionService = refundExecutionService;
    }

    @RabbitListener(queues = "${mall.messaging.refund-queue:mall.refund.requested}")
    public void consume(String payload) {
        RefundRequestedEvent event;
        try {
            event = objectMapper.readValue(payload, RefundRequestedEvent.class);
            validate(event);
        } catch (JsonProcessingException | IllegalArgumentException exception) {
            throw new AmqpRejectAndDontRequeueException("invalid refund event", exception);
        }

        try {
            refundExecutionService.execute(event);
        } catch (RefundConflictException exception) {
            throw new AmqpRejectAndDontRequeueException("refund fingerprint conflict", exception);
        }
    }

    private static void validate(RefundRequestedEvent event) {
        if (event.eventId() == null || event.eventId().isBlank()
                || event.proposalId() == null || event.proposalId().isBlank()
                || event.orderId() == null || event.orderId() <= 0
                || event.memberId() == null || event.memberId() <= 0
                || !"ALIPAY".equals(event.provider())
                || event.refundAmount() == null || event.refundAmount().signum() <= 0
                || event.idempotencyKey() == null || event.idempotencyKey().isBlank()) {
            throw new IllegalArgumentException("refund event is incomplete");
        }
    }
}
