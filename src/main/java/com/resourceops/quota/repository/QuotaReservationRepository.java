package com.resourceops.quota.repository;

import com.resourceops.common.enums.QuotaReservationStatus;
import com.resourceops.quota.entity.QuotaReservation;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface QuotaReservationRepository extends JpaRepository<QuotaReservation, Long> {

    Optional<QuotaReservation> findByRequestIdAndStatus(Long requestId, QuotaReservationStatus status);
}
