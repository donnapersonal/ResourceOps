package com.resourceops.resource.repository;

import com.resourceops.common.enums.ResourceInstanceStatus;
import com.resourceops.common.enums.ResourceType;
import com.resourceops.resource.entity.ResourceInstance;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ResourceInstanceRepository extends JpaRepository<ResourceInstance, Long> {

    Optional<ResourceInstance> findByRequestId(Long requestId);

    Optional<ResourceInstance> findByTeamIdAndResourceTypeAndResourceName(Long teamId, ResourceType resourceType, String resourceName);

    List<ResourceInstance> findTop100ByStatusAndExpiresAtBeforeOrderByExpiresAtAsc(ResourceInstanceStatus status, Instant expiresAt);
}
