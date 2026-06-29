package com.resourceops.provisioning.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resourceops.audit.service.AuditService;
import com.resourceops.common.enums.AuditAction;
import com.resourceops.common.enums.ProvisioningTaskStatus;
import com.resourceops.common.enums.ResourceInstanceStatus;
import com.resourceops.common.enums.ResourceRequestStatus;
import com.resourceops.kafka.dlq.DlqEvent;
import com.resourceops.kafka.dlq.DlqEventService;
import com.resourceops.kafka.event.DeprovisionRequestedEvent;
import com.resourceops.kafka.event.DlqPublishedEvent;
import com.resourceops.kafka.event.KafkaTopics;
import com.resourceops.kafka.event.ProvisionFailedEvent;
import com.resourceops.kafka.event.ProvisionRequestedEvent;
import com.resourceops.kafka.event.ProvisionSucceededEvent;
import com.resourceops.messaging.entity.ProcessedEvent;
import com.resourceops.messaging.repository.ProcessedEventRepository;
import com.resourceops.outbox.service.OutboxService;
import com.resourceops.provisioning.entity.ProvisioningTask;
import com.resourceops.provisioning.provisioner.ProvisionResult;
import com.resourceops.provisioning.provisioner.ProvisionerRegistry;
import com.resourceops.provisioning.repository.ProvisioningTaskRepository;
import com.resourceops.quota.service.QuotaService;
import com.resourceops.resource.entity.ResourceInstance;
import com.resourceops.resource.entity.ResourceRequest;
import com.resourceops.resource.repository.ResourceInstanceRepository;
import com.resourceops.resource.statemachine.ResourceRequestStateMachine;
import io.micrometer.core.instrument.MeterRegistry;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;

@Service
/**
 * Handles at-least-once provisioning events. The processed_events table and deterministic
 * resource names make repeated Kafka deliveries safe.
 */
public class ProvisioningWorkflowService {

    public static final String PROVISIONING_CONSUMER = "provisioning-worker";
    public static final String DEPROVISIONING_CONSUMER = "deprovisioning-worker";

    private final ProvisioningTaskRepository provisioningTaskRepository;
    private final ResourceInstanceRepository resourceInstanceRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final ProvisionerRegistry provisionerRegistry;
    private final ResourceRequestStateMachine stateMachine;
    private final QuotaService quotaService;
    private final AuditService auditService;
    private final OutboxService outboxService;
    private final DlqEventService dlqEventService;
    private final ObjectMapper objectMapper;
    private final MeterRegistry meterRegistry;
    private final Clock clock;

    public ProvisioningWorkflowService(
            ProvisioningTaskRepository provisioningTaskRepository,
            ResourceInstanceRepository resourceInstanceRepository,
            ProcessedEventRepository processedEventRepository,
            ProvisionerRegistry provisionerRegistry,
            ResourceRequestStateMachine stateMachine,
            QuotaService quotaService,
            AuditService auditService,
            OutboxService outboxService,
            DlqEventService dlqEventService,
            ObjectMapper objectMapper,
            MeterRegistry meterRegistry,
            Clock clock
    ) {
        this.provisioningTaskRepository = provisioningTaskRepository;
        this.resourceInstanceRepository = resourceInstanceRepository;
        this.processedEventRepository = processedEventRepository;
        this.provisionerRegistry = provisionerRegistry;
        this.stateMachine = stateMachine;
        this.quotaService = quotaService;
        this.auditService = auditService;
        this.outboxService = outboxService;
        this.dlqEventService = dlqEventService;
        this.objectMapper = objectMapper;
        this.meterRegistry = meterRegistry;
        this.clock = clock;
    }

    @Transactional
    public void handleProvisionRequested(String eventId, ProvisionRequestedEvent event) {
        if (processedEventRepository.existsByEventIdAndConsumerName(eventId, PROVISIONING_CONSUMER)) {
            return;
        }

        ProvisioningTask task = provisioningTaskRepository.findById(event.taskId())
                .orElseThrow(() -> new IllegalStateException("Provisioning task not found: " + event.taskId()));
        ResourceRequest request = task.getRequest();
        Instant now = Instant.now(clock);

        try {
            markProvisioningStarted(task, request, now);
            ProvisionResult result = provisionerRegistry.get(request.getResourceType())
                    .provision(request, task.getIdempotencyKey());
            completeProvisioning(eventId, task, request, result, now);
        } catch (Exception ex) {
            handleProvisioningFailure(eventId, task, request, ex, now);
        }
    }

    @Transactional
    public void handleDeprovisionRequested(String eventId, DeprovisionRequestedEvent event) {
        if (processedEventRepository.existsByEventIdAndConsumerName(eventId, DEPROVISIONING_CONSUMER)) {
            return;
        }

        ResourceInstance instance = resourceInstanceRepository.findById(event.resourceInstanceId())
                .orElseThrow(() -> new IllegalStateException("Resource instance not found: " + event.resourceInstanceId()));
        ResourceRequest request = instance.getRequest();
        Instant now = Instant.now(clock);

        try {
            provisionerRegistry.get(instance.getResourceType()).deprovision(instance, "resource-instance-" + instance.getId());
            ResourceInstanceStatus oldInstanceStatus = instance.getStatus();
            instance.setStatus(ResourceInstanceStatus.DELETED);
            instance.setDeletedAt(now);
            transitionRequest(request, ResourceRequestStatus.DELETED, AuditAction.DEPROVISION_SUCCEEDED, "Resource deprovisioned");
            quotaService.releaseUsed(request, "Released used quota after deprovisioning");
            processedEventRepository.save(new ProcessedEvent(eventId, DEPROVISIONING_CONSUMER, now));
            auditService.record(null, AuditAction.DEPROVISION_SUCCEEDED, AuditService.TARGET_RESOURCE_INSTANCE,
                    instance.getId(), oldInstanceStatus.name(), ResourceInstanceStatus.DELETED.name(), "Resource deprovisioned");
        } catch (Exception ex) {
            ResourceInstanceStatus oldInstanceStatus = instance.getStatus();
            instance.setStatus(ResourceInstanceStatus.ACTIVE);
            transitionRequest(request, ResourceRequestStatus.ACTIVE, AuditAction.DEPROVISION_REQUESTED,
                    "Deprovisioning failed and resource was restored to ACTIVE: " + ex.getMessage());
            auditService.record(null, AuditAction.DEPROVISION_REQUESTED, AuditService.TARGET_RESOURCE_INSTANCE,
                    instance.getId(), oldInstanceStatus.name(), ResourceInstanceStatus.ACTIVE.name(), ex.getMessage());
            recordDlq(
                    eventId,
                    KafkaTopics.DEPROVISION_REQUESTED,
                    KafkaTopics.DEPROVISION_REQUESTED,
                    "RESOURCE_INSTANCE",
                    instance.getId(),
                    event,
                    ex,
                    KafkaTopics.DEPROVISION_DLQ
            );
            processedEventRepository.save(new ProcessedEvent(eventId, DEPROVISIONING_CONSUMER, now));
        }
    }

    private void markProvisioningStarted(ProvisioningTask task, ResourceRequest request, Instant now) {
        if (task.getStatus() == ProvisioningTaskStatus.SUCCEEDED) {
            return;
        }
        ProvisioningTaskStatus oldTaskStatus = task.getStatus();
        task.setStatus(ProvisioningTaskStatus.RUNNING);
        task.setUpdatedAt(now);
        if (request.getStatus() == ResourceRequestStatus.APPROVED) {
            transitionRequest(request, ResourceRequestStatus.PROVISIONING, AuditAction.PROVISIONING_STARTED,
                    "Provisioning worker started task");
        }
        auditService.record(null, AuditAction.PROVISIONING_STARTED, AuditService.TARGET_PROVISIONING_TASK,
                task.getId(), oldTaskStatus.name(), ProvisioningTaskStatus.RUNNING.name(), "Provisioning worker started task");
    }

    private void completeProvisioning(String eventId, ProvisioningTask task, ResourceRequest request, ProvisionResult result, Instant now) {
        ResourceInstance instance = resourceInstanceRepository
                .findByTeamIdAndResourceTypeAndResourceName(request.getTeam().getId(), request.getResourceType(), request.getResourceName())
                .orElseGet(() -> resourceInstanceRepository.save(new ResourceInstance(request, result.endpoint(), now)));

        ResourceInstanceStatus oldInstanceStatus = instance.getStatus();
        instance.setEndpoint(result.endpoint());
        instance.setStatus(ResourceInstanceStatus.ACTIVE);
        instance.setDeletedAt(null);

        ProvisioningTaskStatus oldTaskStatus = task.getStatus();
        task.setStatus(ProvisioningTaskStatus.SUCCEEDED);
        task.setLastError(null);
        task.setUpdatedAt(now);
        transitionRequest(request, ResourceRequestStatus.ACTIVE, AuditAction.PROVISIONING_SUCCEEDED,
                "Resource provisioned successfully");
        quotaService.convertReservedToUsed(request);
        processedEventRepository.save(new ProcessedEvent(eventId, PROVISIONING_CONSUMER, now));
        auditService.record(null, AuditAction.PROVISIONING_SUCCEEDED, AuditService.TARGET_PROVISIONING_TASK,
                task.getId(), oldTaskStatus.name(), ProvisioningTaskStatus.SUCCEEDED.name(), "Provisioning succeeded");
        auditService.record(null, AuditAction.PROVISIONING_SUCCEEDED, AuditService.TARGET_RESOURCE_INSTANCE,
                instance.getId(), oldInstanceStatus.name(), ResourceInstanceStatus.ACTIVE.name(), "Resource instance active");

        outboxService.createEvent(
                "PROVISIONING_TASK",
                task.getId(),
                KafkaTopics.PROVISION_SUCCEEDED,
                KafkaTopics.PROVISION_SUCCEEDED,
                new ProvisionSucceededEvent(
                        task.getId(),
                        request.getId(),
                        instance.getId(),
                        request.getTeam().getId(),
                        request.getResourceType(),
                        request.getResourceName(),
                        instance.getEndpoint()
                )
        );
        meterRegistry.counter("resourceops.provisioning.succeeded", "resourceType", request.getResourceType().name()).increment();
    }

    private void handleProvisioningFailure(String eventId, ProvisioningTask task, ResourceRequest request, Exception ex, Instant now) {
        int nextRetryCount = task.getRetryCount() + 1;
        ProvisioningTaskStatus oldTaskStatus = task.getStatus();
        task.setRetryCount(nextRetryCount);
        task.setLastError(ex.getMessage());
        task.setUpdatedAt(now);

        if (nextRetryCount < task.getMaxRetry()) {
            task.setStatus(ProvisioningTaskStatus.RETRYING);
            meterRegistry.counter("resourceops.provisioning.retry", "resourceType", request.getResourceType().name()).increment();
            auditService.record(null, AuditAction.PROVISIONING_RETRIED, AuditService.TARGET_PROVISIONING_TASK,
                    task.getId(), oldTaskStatus.name(), ProvisioningTaskStatus.RETRYING.name(),
                    "Retry scheduled after failure: " + ex.getMessage());
            outboxService.createEvent(
                    "PROVISIONING_TASK",
                    task.getId(),
                    KafkaTopics.PROVISION_REQUESTED,
                    KafkaTopics.PROVISION_REQUESTED,
                    new ProvisionRequestedEvent(
                            task.getId(),
                            request.getId(),
                            request.getTeam().getId(),
                            request.getResourceType(),
                            request.getResourceName(),
                            task.getIdempotencyKey()
                    )
            );
        } else {
            task.setStatus(ProvisioningTaskStatus.FAILED);
            meterRegistry.counter("resourceops.provisioning.failed", "resourceType", request.getResourceType().name()).increment();
            transitionRequest(request, ResourceRequestStatus.PROVISION_FAILED, AuditAction.PROVISIONING_FAILED,
                    "Provisioning failed after max retries: " + ex.getMessage());
            quotaService.releaseReservation(request, null, "Released reserved quota after provisioning failure");
            auditService.record(null, AuditAction.PROVISIONING_FAILED, AuditService.TARGET_PROVISIONING_TASK,
                    task.getId(), oldTaskStatus.name(), ProvisioningTaskStatus.FAILED.name(), ex.getMessage());
            outboxService.createEvent(
                    "PROVISIONING_TASK",
                    task.getId(),
                    KafkaTopics.PROVISION_FAILED,
                    KafkaTopics.PROVISION_FAILED,
                    new ProvisionFailedEvent(
                            task.getId(),
                            request.getId(),
                            request.getTeam().getId(),
                            request.getResourceType(),
                            request.getResourceName(),
                            ex.getMessage()
                    )
            );
            recordDlq(
                    eventId,
                    KafkaTopics.PROVISION_REQUESTED,
                    KafkaTopics.PROVISION_REQUESTED,
                    "PROVISIONING_TASK",
                    task.getId(),
                    new ProvisionRequestedEvent(
                            task.getId(),
                            request.getId(),
                            request.getTeam().getId(),
                            request.getResourceType(),
                            request.getResourceName(),
                            task.getIdempotencyKey()
                    ),
                    ex,
                    KafkaTopics.PROVISION_DLQ
            );
        }
        processedEventRepository.save(new ProcessedEvent(eventId, PROVISIONING_CONSUMER, now));
    }

    private void recordDlq(
            String originalEventId,
            String originalTopic,
            String eventType,
            String aggregateType,
            Long aggregateId,
            Object originalPayload,
            Exception ex,
            String dlqTopic
    ) {
        String payload = serialize(originalPayload);
        DlqEvent dlqEvent = dlqEventService.record(
                originalEventId,
                originalTopic,
                eventType,
                aggregateType,
                aggregateId,
                payload,
                ex.getMessage()
        );
        outboxService.createEvent(
                "DLQ_EVENT",
                dlqEvent.getId(),
                dlqTopic,
                dlqTopic,
                new DlqPublishedEvent(
                        dlqEvent.getId(),
                        originalEventId,
                        originalTopic,
                        eventType,
                        aggregateType,
                        aggregateId,
                        ex.getMessage()
                )
        );
        meterRegistry.counter("resourceops.dlq.created", "topic", originalTopic).increment();
    }

    private String serialize(Object payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JsonProcessingException ex) {
            throw new IllegalStateException("Failed to serialize DLQ payload", ex);
        }
    }

    private void transitionRequest(ResourceRequest request, ResourceRequestStatus next, AuditAction action, String reason) {
        ResourceRequestStatus previous = request.getStatus();
        if (previous != next) {
            stateMachine.assertTransition(previous, next);
            request.setStatus(next);
            request.setUpdatedAt(Instant.now(clock));
            auditService.record(null, action, AuditService.TARGET_RESOURCE_REQUEST,
                    request.getId(), previous.name(), next.name(), reason);
        }
    }
}
