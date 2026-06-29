package com.resourceops.resource.repository;

import com.resourceops.common.enums.ResourceRequestStatus;
import com.resourceops.common.enums.ResourceType;
import com.resourceops.resource.entity.ResourceRequest;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;

public interface ResourceRequestRepository extends JpaRepository<ResourceRequest, Long> {

    List<ResourceRequest> findByRequesterIdOrderByCreatedAtDesc(Long requesterId);

    List<ResourceRequest> findByTeamIdOrderByCreatedAtDesc(Long teamId);

    boolean existsByTeamIdAndResourceTypeAndResourceNameAndStatusIn(
            Long teamId,
            ResourceType resourceType,
            String resourceName,
            Collection<ResourceRequestStatus> statuses
    );
}
