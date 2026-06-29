package com.resourceops.kafka.producer;

import com.resourceops.outbox.entity.OutboxEvent;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaTemplate;
import org.springframework.kafka.support.KafkaHeaders;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;

import java.util.concurrent.TimeUnit;

@Component
@ConditionalOnProperty(prefix = "resourceops.kafka", name = "enabled", havingValue = "true", matchIfMissing = true)
public class KafkaEventPublisher implements EventPublisher {

    private final KafkaTemplate<String, String> kafkaTemplate;

    public KafkaEventPublisher(KafkaTemplate<String, String> kafkaTemplate) {
        this.kafkaTemplate = kafkaTemplate;
    }

    @Override
    public void publish(OutboxEvent event) throws Exception {
        var message = MessageBuilder.withPayload(event.getPayload())
                .setHeader(KafkaHeaders.TOPIC, event.getTopic())
                .setHeader(KafkaHeaders.KEY, event.getAggregateType() + "-" + event.getAggregateId())
                .setHeader("eventId", event.getEventId())
                .setHeader("eventType", event.getEventType())
                .build();
        kafkaTemplate.send(message).get(10, TimeUnit.SECONDS);
    }
}
