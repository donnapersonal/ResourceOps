package com.resourceops.messaging.repository;

import com.resourceops.messaging.entity.ProcessedEvent;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ProcessedEventRepository extends JpaRepository<ProcessedEvent, Long> {

    boolean existsByEventIdAndConsumerName(String eventId, String consumerName);
}
