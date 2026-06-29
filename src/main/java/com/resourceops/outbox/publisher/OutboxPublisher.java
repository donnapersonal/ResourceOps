package com.resourceops.outbox.publisher;

import com.resourceops.common.enums.OutboxStatus;
import com.resourceops.kafka.producer.EventPublisher;
import com.resourceops.outbox.entity.OutboxEvent;
import com.resourceops.outbox.repository.OutboxEventRepository;
import io.micrometer.core.instrument.MeterRegistry;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.PageRequest;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Component
@ConditionalOnProperty(prefix = "resourceops.outbox", name = "enabled", havingValue = "true", matchIfMissing = true)
/**
 * Publishes committed outbox records to Kafka. Business transactions never call Kafka directly;
 * this worker is the retryable bridge between local database state and asynchronous messaging.
 */
public class OutboxPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxPublisher.class);

    private final OutboxEventRepository outboxEventRepository;
    private final EventPublisher eventPublisher;
    private final Clock clock;
    private final MeterRegistry meterRegistry;
    private final int batchSize;
    private final int maxAttempts;

    public OutboxPublisher(
            OutboxEventRepository outboxEventRepository,
            EventPublisher eventPublisher,
            Clock clock,
            MeterRegistry meterRegistry,
            @Value("${resourceops.outbox.batch-size:50}") int batchSize,
            @Value("${resourceops.outbox.max-attempts:5}") int maxAttempts
    ) {
        this.outboxEventRepository = outboxEventRepository;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
        this.meterRegistry = meterRegistry;
        this.batchSize = batchSize;
        this.maxAttempts = maxAttempts;
    }

    @Scheduled(fixedDelayString = "${resourceops.outbox.fixed-delay-ms:5000}")
    @Transactional
    public void publishPending() {
        List<OutboxEvent> events = outboxEventRepository.findByStatusInOrderByCreatedAtAsc(
                List.of(OutboxStatus.PENDING, OutboxStatus.FAILED),
                PageRequest.of(0, batchSize)
        );

        for (OutboxEvent event : events) {
            if (event.getRetryCount() >= maxAttempts) {
                continue;
            }
            publishOne(event);
        }
    }

    private void publishOne(OutboxEvent event) {
        try {
            eventPublisher.publish(event);
            event.setStatus(OutboxStatus.PUBLISHED);
            event.setPublishedAt(Instant.now(clock));
            event.setLastError(null);
            meterRegistry.counter("resourceops.outbox.published", "topic", event.getTopic()).increment();
        } catch (Exception ex) {
            event.setRetryCount(event.getRetryCount() + 1);
            event.setLastError(ex.getMessage());
            event.setStatus(event.getRetryCount() >= maxAttempts ? OutboxStatus.FAILED : OutboxStatus.PENDING);
            meterRegistry.counter("resourceops.outbox.publish.failed", "topic", event.getTopic()).increment();
            log.warn("Failed to publish outbox event {} attempt {}/{}", event.getEventId(), event.getRetryCount(), maxAttempts, ex);
        }
    }
}
