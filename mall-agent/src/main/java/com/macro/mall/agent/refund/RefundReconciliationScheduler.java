package com.macro.mall.agent.refund;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
public class RefundReconciliationScheduler {
    private static final int DEFAULT_BATCH_SIZE = 20;

    private final RefundExecutionService refundExecutionService;
    private final int batchSize;

    public RefundReconciliationScheduler(
            RefundExecutionService refundExecutionService,
            @org.springframework.beans.factory.annotation.Value(
                    "${mall.messaging.reconciliation-batch-size:20}") int batchSize) {
        this.refundExecutionService = refundExecutionService;
        this.batchSize = batchSize > 0 ? batchSize : DEFAULT_BATCH_SIZE;
    }

    @Scheduled(fixedDelayString = "${mall.messaging.reconciliation-poll-delay:30000}")
    public void reconcilePendingRefunds() {
        refundExecutionService.reconcileUnknown(batchSize);
    }
}
