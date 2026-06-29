package com.resourceops.kafka.consumer;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.resourceops.kafka.event.KafkaTopics;
import com.resourceops.kafka.event.ProvisionRequestedEvent;
import com.resourceops.provisioning.worker.ProvisioningWorker;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.annotation.KafkaListener;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "resourceops.kafka", name = "consumers-enabled", havingValue = "true", matchIfMissing = true)
public class ProvisioningKafkaListener {

    private final ObjectMapper objectMapper;
    private final ProvisioningWorker provisioningWorker;

    public ProvisioningKafkaListener(ObjectMapper objectMapper, ProvisioningWorker provisioningWorker) {
        this.objectMapper = objectMapper;
        this.provisioningWorker = provisioningWorker;
    }

    @KafkaListener(topics = KafkaTopics.PROVISION_REQUESTED, groupId = "${spring.kafka.consumer.group-id}")
    public void onMessage(String payload, @Header(name = "eventId") String eventId) throws Exception {
        provisioningWorker.handle(eventId, objectMapper.readValue(payload, ProvisionRequestedEvent.class));
    }
}
