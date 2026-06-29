package com.resourceops.outbox.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resourceops.common.exception.ApiException;
import com.resourceops.common.exception.ErrorCode;
import com.resourceops.outbox.entity.OutboxEvent;
import com.resourceops.outbox.repository.OutboxEventRepository;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Instant;

@Service
public class OutboxService {

    private final OutboxEventRepository outboxEventRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public OutboxService(OutboxEventRepository outboxEventRepository, ObjectMapper objectMapper, Clock clock) {
        this.outboxEventRepository = outboxEventRepository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    public OutboxEvent createEvent(String aggregateType, Long aggregateId, String eventType, String topic, Object payload) {
        try {
            String json = objectMapper.writeValueAsString(payload);
            return createRawEvent(aggregateType, aggregateId, eventType, topic, json);
        } catch (JsonProcessingException ex) {
            throw new ApiException(ErrorCode.INTERNAL_ERROR, "Failed to serialize outbox event");
        }
    }

    public OutboxEvent createRawEvent(String aggregateType, Long aggregateId, String eventType, String topic, String payload) {
        return outboxEventRepository.save(new OutboxEvent(
                aggregateType,
                aggregateId,
                eventType,
                topic,
                payload,
                Instant.now(clock)
        ));
    }
}
