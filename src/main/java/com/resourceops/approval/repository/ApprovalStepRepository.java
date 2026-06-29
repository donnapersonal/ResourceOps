package com.resourceops.approval.repository;

import com.resourceops.approval.entity.ApprovalStep;
import com.resourceops.common.enums.ApprovalStepStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ApprovalStepRepository extends JpaRepository<ApprovalStep, Long> {

    List<ApprovalStep> findByRequestIdOrderBySequenceOrderAsc(Long requestId);

    Optional<ApprovalStep> findFirstByRequestIdAndStatusOrderBySequenceOrderAsc(Long requestId, ApprovalStepStatus status);

    boolean existsByRequestId(Long requestId);
}
