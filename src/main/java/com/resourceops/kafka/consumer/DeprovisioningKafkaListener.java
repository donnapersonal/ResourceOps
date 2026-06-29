package com.resourceops.kafka.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.resourceops.kafka.event.DeprovisionRequestedEvent;
import com.resourceops.kafka.event.KafkaTopics;
import com.resourceops.provisioning.worker.DeprovisioningWorker;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "resourceops.kafka", name = "consumers-enabled", havingValue = "true", matchIfMissing = true)
public class DeprovisioningKafkaListener {

    private final ObjectMapper objectMapper;
    private final DeprovisioningWorker deprovisioningWorker;

    public DeprovisioningKafkaListener(ObjectMapper objectMapper, DeprovisioningWorker deprovisioningWorker) {
        this.objectMapper = objectMapper;
        this.deprovisioningWorker = deprovisioningWorker;
    }

    @KafkaListener(topics = KafkaTopics.DEPROVISION_REQUESTED, groupId = "${spring.kafka.consumer.group-id}")
    public void onMessage(String payload, @Header(name = "eventId") String eventId) throws Exception {
        deprovisioningWorker.handle(eventId, objectMapper.readValue(payload, DeprovisionRequestedEvent.class));
    }
}
