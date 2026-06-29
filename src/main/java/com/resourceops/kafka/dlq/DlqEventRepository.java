package com.resourceops.kafka.dlq;

import com.resourceops.common.enums.DlqEventStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface DlqEventRepository extends JpaRepository<DlqEvent, Long> {

    List<DlqEvent> findByStatusOrderByCreatedAtDesc(DlqEventStatus status);
}
