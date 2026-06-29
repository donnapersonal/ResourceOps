package com.resourceops.resource.entity;

import com.resourceops.common.enums.ResourceEnvironment;
import com.resourceops.common.enums.ResourceRequestStatus;
import com.resourceops.common.enums.ResourceType;
import com.resourceops.team.entity.Team;
import com.resourceops.user.entity.UserAccount;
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
import jakarta.persistence.Version;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.Instant;

@Getter
@Setter
@NoArgsConstructor
@Entity
@Table(name = "resource_requests")
public class ResourceRequest {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "requester_id", nullable = false)
    private UserAccount requester;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "team_id", nullable = false)
    private Team team;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private ResourceType resourceType;

    @Column(nullable = false, length = 180)
    private String resourceName;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ResourceEnvironment environment;

    @Column(nullable = false)
    private long requestedAmount;

    @Column(nullable = false, length = 1000)
    private String reason;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 50)
    private ResourceRequestStatus status;

    private Instant expiresAt;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @Version
    private long version;

    public ResourceRequest(
            UserAccount requester,
            ResourceType resourceType,
            String resourceName,
            ResourceEnvironment environment,
            long requestedAmount,
            String reason,
            Instant expiresAt,
            ResourceRequestStatus status,
            Instant now
    ) {
        this.requester = requester;
        this.team = requester.getTeam();
        this.resourceType = resourceType;
        this.resourceName = resourceName;
        this.environment = environment;
        this.requestedAmount = requestedAmount;
        this.reason = reason;
        this.expiresAt = expiresAt;
        this.status = status;
        this.createdAt = now;
        this.updatedAt = now;
    }
}
