package com.resourceops.kafka.dlq;

import com.resourceops.audit.service.AuditService;
import com.resourceops.common.enums.AuditAction;
import com.resourceops.common.enums.DlqEventStatus;
import com.resourceops.common.exception.ApiException;
import com.resourceops.common.exception.ErrorCode;
import com.resourceops.outbox.service.OutboxService;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
public class DlqEventService {

    private final DlqEventRepository dlqEventRepository;
    private final OutboxService outboxService;
    private final AuditService auditService;
    private final Clock clock;

    public DlqEventService(
            DlqEventRepository dlqEventRepository,
            OutboxService outboxService,
            AuditService auditService,
            Clock clock
    ) {
        this.dlqEventRepository = dlqEventRepository;
        this.outboxService = outboxService;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional
    public DlqEvent record(
            String originalEventId,
            String originalTopic,
            String eventType,
            String aggregateType,
            Long aggregateId,
            String payload,
            String errorMessage
    ) {
        DlqEvent event = dlqEventRepository.save(new DlqEvent(
                originalEventId,
                originalTopic,
                eventType,
                aggregateType,
                aggregateId,
                payload,
                truncate(errorMessage),
                Instant.now(clock)
        ));
        auditService.record(null, AuditAction.DLQ_EVENT_CREATED, "DLQ_EVENT", event.getId(),
                null, DlqEventStatus.OPEN.name(), truncate(errorMessage));
        return event;
    }

    @Transactional(readOnly = true)
    public List<DlqEventResponse> openEvents() {
        return dlqEventRepository.findByStatusOrderByCreatedAtDesc(DlqEventStatus.OPEN).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public DlqEventResponse replay(Long id) {
        DlqEvent event = getEvent(id);
        if (event.getStatus() == DlqEventStatus.RESOLVED) {
            throw new ApiException(ErrorCode.INVALID_STATE, "Resolved DLQ events cannot be replayed");
        }
        Instant now = Instant.now(clock);
        outboxService.createRawEvent(
                event.getAggregateType(),
                event.getAggregateId(),
                event.getEventType(),
                event.getOriginalTopic(),
                event.getPayload()
        );
        event.setStatus(DlqEventStatus.REPLAYED);
        event.setReplayCount(event.getReplayCount() + 1);
        event.setReplayedAt(now);
        auditService.record(null, AuditAction.DLQ_EVENT_REPLAYED, "DLQ_EVENT", event.getId(),
                DlqEventStatus.OPEN.name(), DlqEventStatus.REPLAYED.name(), "DLQ event replayed to " + event.getOriginalTopic());
        return toResponse(event);
    }

    @Transactional
    public DlqEventResponse resolve(Long id) {
        DlqEvent event = getEvent(id);
        Instant now = Instant.now(clock);
        DlqEventStatus old = event.getStatus();
        event.setStatus(DlqEventStatus.RESOLVED);
        event.setResolvedAt(now);
        auditService.record(null, AuditAction.DLQ_EVENT_RESOLVED, "DLQ_EVENT", event.getId(),
                old.name(), DlqEventStatus.RESOLVED.name(), "DLQ event resolved");
        return toResponse(event);
    }

    private DlqEvent getEvent(Long id) {
        return dlqEventRepository.findById(id)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "DLQ event not found"));
    }

    private DlqEventResponse toResponse(DlqEvent event) {
        return new DlqEventResponse(
                event.getId(),
                event.getOriginalEventId(),
                event.getOriginalTopic(),
                event.getEventType(),
                event.getAggregateType(),
                event.getAggregateId(),
                event.getErrorMessage(),
                event.getStatus(),
                event.getReplayCount(),
                event.getCreatedAt(),
                event.getReplayedAt(),
                event.getResolvedAt()
        );
    }

    private String truncate(String value) {
        if (value == null) {
            return "Unknown error";
        }
        return value.length() <= 2000 ? value : value.substring(0, 2000);
    }
}
