package com.resourceops.provisioning.repository;

import com.resourceops.common.enums.ProvisioningTaskStatus;
import com.resourceops.provisioning.entity.ProvisioningTask;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ProvisioningTaskRepository extends JpaRepository<ProvisioningTask, Long> {

    Optional<ProvisioningTask> findFirstByRequestIdOrderByCreatedAtDesc(Long requestId);

    boolean existsByRequestIdAndStatusIn(Long requestId, Collection<ProvisioningTaskStatus> statuses);

    List<ProvisioningTask> findByStatusOrderByUpdatedAtAsc(ProvisioningTaskStatus status);
}
