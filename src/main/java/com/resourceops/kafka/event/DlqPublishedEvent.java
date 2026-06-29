package com.resourceops.kafka.event;

public record DlqPublishedEvent(
        Long dlqEventId,
        String originalEventId,
        String originalTopic,
        String eventType,
        String aggregateType,
        Long aggregateId,
        String errorMessage
) {
}
