package com.resourceops.quota.entity;

import com.resourceops.common.enums.QuotaReservationStatus;
import com.resourceops.common.enums.ResourceType;
import com.resourceops.resource.entity.ResourceRequest;
import com.resourceops.team.entity.Team;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "quota_reservations")
public class QuotaReservation {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "request_id", nullable = false)
    private ResourceRequest request;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_id", nullable = false)
    private Team team;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private ResourceType resourceType;

    @Column(nullable = false)
    private long reservedAmount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private QuotaReservationStatus status;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant releasedAt;

    public QuotaReservation(ResourceRequest request, long reservedAmount, Instant createdAt) {
        this.request = request;
        this.team = request.getTeam();
        this.resourceType = request.getResourceType();
        this.reservedAmount = reservedAmount;
        this.status = QuotaReservationStatus.ACTIVE;
        this.createdAt = createdAt;
    }
}
