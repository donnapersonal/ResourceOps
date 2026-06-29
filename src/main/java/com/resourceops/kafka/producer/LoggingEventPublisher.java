package com.resourceops.kafka.producer;

import com.resourceops.outbox.entity.OutboxEvent;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "resourceops.kafka", name = "enabled", havingValue = "false")
public class LoggingEventPublisher implements EventPublisher {

    private static final Logger log = LoggerFactory.getLogger(LoggingEventPublisher.class);

    @Override
    public void publish(OutboxEvent event) {
        log.info("Kafka disabled; marking outbox event {} ({}) as published for local/test mode", event.getEventId(), event.getEventType());
    }
}
