package com.resourceops.resource.entity;

import com.resourceops.common.enums.ResourceInstanceStatus;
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
@Table(name = "resource_instances", uniqueConstraints = {
        @UniqueConstraint(name = "uk_resource_instance_name", columnNames = {"team_id", "resource_type", "resource_name"})
})
public class ResourceInstance {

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

    @Column(nullable = false, length = 180)
    private String resourceName;

    @Column(nullable = false, length = 500)
    private String endpoint;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private ResourceInstanceStatus status;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant expiresAt;

    private Instant deletedAt;

    @Version
    private long version;

    public ResourceInstance(ResourceRequest request, String endpoint, Instant now) {
        this.request = request;
        this.team = request.getTeam();
        this.resourceType = request.getResourceType();
        this.resourceName = request.getResourceName();
        this.endpoint = endpoint;
        this.status = ResourceInstanceStatus.ACTIVE;
        this.createdAt = now;
        this.expiresAt = request.getExpiresAt();
    }
}
