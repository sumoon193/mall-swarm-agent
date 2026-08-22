package com.macro.mall.agent.messaging;

import java.util.List;

public interface OutboxRepository {
    List<OutboxMessage> findPending(int limit);

    void markPublished(String eventId);

    void markRetry(String eventId, String reason);
}
