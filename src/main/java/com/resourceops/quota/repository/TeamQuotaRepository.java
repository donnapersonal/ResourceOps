package com.resourceops.quota.repository;

import com.resourceops.common.enums.ResourceType;
import com.resourceops.quota.entity.TeamQuota;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface TeamQuotaRepository extends JpaRepository<TeamQuota, Long> {

    List<TeamQuota> findByTeamIdOrderByResourceType(Long teamId);

    Optional<TeamQuota> findByTeamIdAndResourceType(Long teamId, ResourceType resourceType);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("""
            select q from TeamQuota q
            where q.team.id = :teamId and q.resourceType = :resourceType
            """)
    Optional<TeamQuota> findForUpdate(@Param("teamId") Long teamId, @Param("resourceType") ResourceType resourceType);
}
