package com.resourceops.kafka.dlq;

import com.resourceops.common.enums.DlqEventStatus;

import java.time.Instant;

public record DlqEventResponse(
        Long id,
        String originalEventId,
        String originalTopic,
        String eventType,
        String aggregateType,
        Long aggregateId,
        String errorMessage,
        DlqEventStatus status,
        int replayCount,
        Instant createdAt,
        Instant replayedAt,
        Instant resolvedAt
) {
}
