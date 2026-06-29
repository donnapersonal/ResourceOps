package com.resourceops.quota.service;

import com.resourceops.audit.service.AuditService;
import com.resourceops.common.enums.AuditAction;
import com.resourceops.common.enums.QuotaReservationStatus;
import com.resourceops.common.enums.ResourceType;
import com.resourceops.common.exception.ApiException;
import com.resourceops.common.exception.ErrorCode;
import com.resourceops.quota.dto.QuotaResponse;
import com.resourceops.quota.entity.QuotaReservation;
import com.resourceops.quota.entity.TeamQuota;
import com.resourceops.quota.repository.QuotaReservationRepository;
import com.resourceops.quota.repository.TeamQuotaRepository;
import com.resourceops.resource.entity.ResourceRequest;
import com.resourceops.team.entity.Team;
import com.resourceops.team.repository.TeamRepository;
import com.resourceops.user.entity.UserAccount;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.List;

@Service
/**
 * Owns all quota mutations. Request services call this instead of editing quota rows directly,
 * which keeps reserved -> used -> released accounting consistent under concurrent approvals.
 */
public class QuotaService {

    private final TeamQuotaRepository teamQuotaRepository;
    private final QuotaReservationRepository quotaReservationRepository;
    private final TeamRepository teamRepository;
    private final AuditService auditService;
    private final Clock clock;

    public QuotaService(
            TeamQuotaRepository teamQuotaRepository,
            QuotaReservationRepository quotaReservationRepository,
            TeamRepository teamRepository,
            AuditService auditService,
            Clock clock
    ) {
        this.teamQuotaRepository = teamQuotaRepository;
        this.quotaReservationRepository = quotaReservationRepository;
        this.teamRepository = teamRepository;
        this.auditService = auditService;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<QuotaResponse> quotasForTeam(Long teamId) {
        return teamQuotaRepository.findByTeamIdOrderByResourceType(teamId).stream()
                .map(this::toResponse)
                .toList();
    }

    @Transactional
    public QuotaResponse updateQuota(Long teamId, ResourceType resourceType, long limitValue) {
        Instant now = Instant.now(clock);
        Team team = teamRepository.findById(teamId)
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Team not found"));
        TeamQuota quota = teamQuotaRepository.findForUpdate(teamId, resourceType)
                .orElseGet(() -> new TeamQuota(team, resourceType, limitValue, now));
        if (limitValue < quota.getUsedValue() + quota.getReservedValue()) {
            throw new ApiException(ErrorCode.CONFLICT, "Quota limit cannot be lower than used + reserved value");
        }
        quota.setLimitValue(limitValue);
        quota.setUpdatedAt(now);
        return toResponse(teamQuotaRepository.save(quota));
    }

    @Transactional
    public void reserve(ResourceRequest request, UserAccount actor) {
        if (quotaReservationRepository.findByRequestIdAndStatus(request.getId(), QuotaReservationStatus.ACTIVE).isPresent()) {
            return;
        }

        TeamQuota quota = teamQuotaRepository.findForUpdate(request.getTeam().getId(), request.getResourceType())
                .orElseThrow(() -> new ApiException(ErrorCode.QUOTA_EXCEEDED, "No quota configured for team/resource type"));
        if (quota.availableValue() < request.getRequestedAmount()) {
            throw new ApiException(
                    ErrorCode.QUOTA_EXCEEDED,
                    "Quota exceeded: available=" + quota.availableValue() + ", requested=" + request.getRequestedAmount()
            );
        }

        Instant now = Instant.now(clock);
        quota.setReservedValue(quota.getReservedValue() + request.getRequestedAmount());
        quota.setUpdatedAt(now);
        quotaReservationRepository.save(new QuotaReservation(request, request.getRequestedAmount(), now));
        auditService.record(actor, AuditAction.QUOTA_RESERVED, AuditService.TARGET_RESOURCE_REQUEST,
                request.getId(), null, QuotaReservationStatus.ACTIVE.name(), "Reserved quota for submitted request");
    }

    @Transactional
    public void convertReservedToUsed(ResourceRequest request) {
        QuotaReservation reservation = quotaReservationRepository
                .findByRequestIdAndStatus(request.getId(), QuotaReservationStatus.ACTIVE)
                .orElseThrow(() -> new ApiException(ErrorCode.CONFLICT, "No active quota reservation for request"));
        TeamQuota quota = teamQuotaRepository.findForUpdate(request.getTeam().getId(), request.getResourceType())
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Quota not found"));

        Instant now = Instant.now(clock);
        quota.setReservedValue(Math.max(0, quota.getReservedValue() - reservation.getReservedAmount()));
        quota.setUsedValue(quota.getUsedValue() + reservation.getReservedAmount());
        quota.setUpdatedAt(now);
        reservation.setStatus(QuotaReservationStatus.CONSUMED);
        reservation.setReleasedAt(now);
        auditService.record(null, AuditAction.QUOTA_CONSUMED, AuditService.TARGET_RESOURCE_REQUEST,
                request.getId(), QuotaReservationStatus.ACTIVE.name(), QuotaReservationStatus.CONSUMED.name(),
                "Converted reserved quota to used quota after successful provisioning");
    }

    @Transactional
    public void releaseReservation(ResourceRequest request, UserAccount actor, String reason) {
        quotaReservationRepository.findByRequestIdAndStatus(request.getId(), QuotaReservationStatus.ACTIVE)
                .ifPresent(reservation -> {
                    TeamQuota quota = teamQuotaRepository.findForUpdate(request.getTeam().getId(), request.getResourceType())
                            .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Quota not found"));
                    Instant now = Instant.now(clock);
                    quota.setReservedValue(Math.max(0, quota.getReservedValue() - reservation.getReservedAmount()));
                    quota.setUpdatedAt(now);
                    reservation.setStatus(QuotaReservationStatus.RELEASED);
                    reservation.setReleasedAt(now);
                    auditService.record(actor, AuditAction.QUOTA_RELEASED, AuditService.TARGET_RESOURCE_REQUEST,
                            request.getId(), QuotaReservationStatus.ACTIVE.name(), QuotaReservationStatus.RELEASED.name(), reason);
                });
    }

    @Transactional
    public void releaseUsed(ResourceRequest request, String reason) {
        TeamQuota quota = teamQuotaRepository.findForUpdate(request.getTeam().getId(), request.getResourceType())
                .orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "Quota not found"));
        Instant now = Instant.now(clock);
        quota.setUsedValue(Math.max(0, quota.getUsedValue() - request.getRequestedAmount()));
        quota.setUpdatedAt(now);
        auditService.record(null, AuditAction.QUOTA_RELEASED, AuditService.TARGET_RESOURCE_REQUEST,
                request.getId(), "USED", "RELEASED", reason);
    }

    private QuotaResponse toResponse(TeamQuota quota) {
        return new QuotaResponse(
                quota.getId(),
                quota.getTeam().getId(),
                quota.getResourceType(),
                quota.getLimitValue(),
                quota.getUsedValue(),
                quota.getReservedValue(),
                quota.availableValue(),
                quota.getVersion()
        );
    }
}
