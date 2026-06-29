package com.resourceops.kafka.dlq;

import com.resourceops.common.enums.DlqEventStatus;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Lob;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "dlq_events")
public class DlqEvent {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(nullable = false, length = 80)
    private String originalEventId;

    @Column(nullable = false, length = 120)
    private String originalTopic;

    @Column(nullable = false, length = 120)
    private String eventType;

    @Column(nullable = false, length = 80)
    private String aggregateType;

    @Column(nullable = false)
    private Long aggregateId;

    @Lob
    @Column(nullable = false)
    private String payload;

    @Column(nullable = false, length = 2000)
    private String errorMessage;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private DlqEventStatus status;

    @Column(nullable = false)
    private int replayCount;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant replayedAt;

    private Instant resolvedAt;

    @Version
    private long version;

    public DlqEvent(
            String originalEventId,
            String originalTopic,
            String eventType,
            String aggregateType,
            Long aggregateId,
            String payload,
            String errorMessage,
            Instant now
    ) {
        this.originalEventId = originalEventId;
        this.originalTopic = originalTopic;
        this.eventType = eventType;
        this.aggregateType = aggregateType;
        this.aggregateId = aggregateId;
        this.payload = payload;
        this.errorMessage = errorMessage;
        this.status = DlqEventStatus.OPEN;
        this.createdAt = now;
    }
}
