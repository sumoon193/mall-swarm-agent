package com.macro.mall.agent.messaging;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.macro.mall.agent.refund.RefundConflictException;
import com.macro.mall.agent.refund.RefundExecutionService;
import com.macro.mall.agent.refund.RefundLedgerStatus;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpRejectAndDontRequeueException;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class RefundRequestConsumerTest {
    @Mock
    private RefundExecutionService refundExecutionService;

    @Test
    void consumesTypedRefundEvent() {
        RefundRequestConsumer consumer =
                new RefundRequestConsumer(new ObjectMapper(), refundExecutionService);
        when(refundExecutionService.execute(any())).thenReturn(RefundLedgerStatus.SUCCEEDED);

        consumer.consume(validPayload());

        verify(refundExecutionService).execute(any());
    }

    @Test
    void acknowledgesUnknownInsteadOfTriggeringBlindBrokerRetry() {
        RefundRequestConsumer consumer =
                new RefundRequestConsumer(new ObjectMapper(), refundExecutionService);
        when(refundExecutionService.execute(any())).thenReturn(RefundLedgerStatus.UNKNOWN);

        assertDoesNotThrow(() -> consumer.consume(validPayload()));
    }

    @Test
    void rejectsMalformedPayloadToDeadLetterQueue() {
        RefundRequestConsumer consumer =
                new RefundRequestConsumer(new ObjectMapper(), refundExecutionService);

        assertThrows(AmqpRejectAndDontRequeueException.class,
                () -> consumer.consume("not-json"));
    }

    @Test
    void rejectsFingerprintConflictToDeadLetterQueue() {
        RefundRequestConsumer consumer =
                new RefundRequestConsumer(new ObjectMapper(), refundExecutionService);
        when(refundExecutionService.execute(any()))
                .thenThrow(new RefundConflictException("conflict"));

        assertThrows(AmqpRejectAndDontRequeueException.class,
                () -> consumer.consume(validPayload()));
    }

    private static String validPayload() {
        return """
                {
                  "eventId":"event-1",
                  "proposalId":"proposal-1",
                  "orderId":42,
                  "memberId":7,
                  "provider":"ALIPAY",
                  "refundAmount":6.00,
                  "idempotencyKey":"refund:proposal-1:v2"
                }
                """;
    }
}
