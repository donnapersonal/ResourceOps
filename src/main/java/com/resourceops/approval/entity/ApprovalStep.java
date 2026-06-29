package com.resourceops.approval.entity;

import com.resourceops.common.enums.ApprovalStepStatus;
import com.resourceops.common.enums.Role;
import com.resourceops.resource.entity.ResourceRequest;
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
@Table(name = "approval_steps", uniqueConstraints = {
        @UniqueConstraint(name = "uk_approval_step_role", columnNames = {"request_id", "approver_role"})
})
public class ApprovalStep {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "request_id", nullable = false)
    private ResourceRequest request;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 40)
    private Role approverRole;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 30)
    private ApprovalStepStatus status;

    @Column(nullable = false)
    private int sequenceOrder;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "assigned_team_id")
    private Team assignedTeam;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "approver_id")
    private UserAccount approver;

    @Column(length = 1000)
    private String decisionReason;

    @Column(nullable = false)
    private Instant createdAt;

    private Instant decidedAt;

    @Version
    private long version;

    public ApprovalStep(ResourceRequest request, Role approverRole, int sequenceOrder, Team assignedTeam, Instant now) {
        this.request = request;
        this.approverRole = approverRole;
        this.sequenceOrder = sequenceOrder;
        this.assignedTeam = assignedTeam;
        this.status = ApprovalStepStatus.PENDING;
        this.createdAt = now;
    }
}
