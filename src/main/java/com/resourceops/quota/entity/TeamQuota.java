package com.resourceops.quota.entity;

import com.resourceops.common.enums.ResourceType;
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
import jakarta.persistence.UniqueConstraint;
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "team_quotas", uniqueConstraints = {
        @UniqueConstraint(name = "uk_team_quota", columnNames = {"team_id", "resource_type"})
})
public class TeamQuota {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_id", nullable = false)
    private Team team;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private ResourceType resourceType;

    @Column(nullable = false)
    private long limitValue;

    @Column(nullable = false)
    private long usedValue;

    @Column(nullable = false)
    private long reservedValue;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    public TeamQuota(Team team, ResourceType resourceType, long limitValue, Instant now) {
        this.team = team;
        this.resourceType = resourceType;
        this.limitValue = limitValue;
        this.usedValue = 0;
        this.reservedValue = 0;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public long availableValue() {
        return limitValue - usedValue - reservedValue;
    }
}
