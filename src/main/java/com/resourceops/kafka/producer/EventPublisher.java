package com.resourceops.kafka.producer;

import com.resourceops.outbox.entity.OutboxEvent;

public interface EventPublisher {
    void publish(OutboxEvent event) throws Exception;
}
