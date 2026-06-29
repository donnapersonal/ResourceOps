package com.resourceops.workflow;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.resourceops.common.enums.ProvisioningTaskStatus;
import com.resourceops.common.enums.ResourceEnvironment;
import com.resourceops.common.enums.ResourceRequestStatus;
import com.resourceops.common.enums.ResourceType;
import com.resourceops.kafka.event.KafkaTopics;
import com.resourceops.kafka.event.ProvisionRequestedEvent;
import com.resourceops.messaging.repository.ProcessedEventRepository;
import com.resourceops.outbox.entity.OutboxEvent;
import com.resourceops.outbox.repository.OutboxEventRepository;
import com.resourceops.provisioning.repository.ProvisioningTaskRepository;
import com.resourceops.provisioning.service.ProvisioningWorkflowService;
import com.resourceops.provisioning.worker.ProvisioningWorker;
import com.resourceops.quota.repository.TeamQuotaRepository;
import com.resourceops.resource.dto.CreateResourceRequest;
import com.resourceops.resource.repository.ResourceInstanceRepository;
import com.resourceops.resource.repository.ResourceRequestRepository;
import com.resourceops.resource.service.ResourceRequestService;
import com.resourceops.user.repository.UserAccountRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Comparator;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class ResourceWorkflowIntegrationTest {

    private final ResourceRequestService resourceRequestService;
    private final UserAccountRepository userAccountRepository;
    private final ResourceRequestRepository resourceRequestRepository;
    private final ProvisioningTaskRepository provisioningTaskRepository;
    private final ResourceInstanceRepository resourceInstanceRepository;
    private final TeamQuotaRepository teamQuotaRepository;
    private final OutboxEventRepository outboxEventRepository;
    private final ProcessedEventRepository processedEventRepository;
    private final ProvisioningWorker provisioningWorker;
    private final ObjectMapper objectMapper;

    @Autowired
    ResourceWorkflowIntegrationTest(
            ResourceRequestService resourceRequestService,
            UserAccountRepository userAccountRepository,
            ResourceRequestRepository resourceRequestRepository,
            ProvisioningTaskRepository provisioningTaskRepository,
            ResourceInstanceRepository resourceInstanceRepository,
            TeamQuotaRepository teamQuotaRepository,
            OutboxEventRepository outboxEventRepository,
            ProcessedEventRepository processedEventRepository,
            ProvisioningWorker provisioningWorker,
            ObjectMapper objectMapper
    ) {
        this.resourceRequestService = resourceRequestService;
        this.userAccountRepository = userAccountRepository;
        this.resourceRequestRepository = resourceRequestRepository;
        this.provisioningTaskRepository = provisioningTaskRepository;
        this.resourceInstanceRepository = resourceInstanceRepository;
        this.teamQuotaRepository = teamQuotaRepository;
        this.outboxEventRepository = outboxEventRepository;
        this.processedEventRepository = processedEventRepository;
        this.provisioningWorker = provisioningWorker;
        this.objectMapper = objectMapper;
    }

    @Test
    void approvesRequestAndProvisionsResourceIdempotently() throws Exception {
        var developer = userAccountRepository.findByEmail("developer@resourceops.dev").orElseThrow();
        var lead = userAccountRepository.findByEmail("lead@resourceops.dev").orElseThrow();
        String resourceName = "payment-events-" + UUID.randomUUID().toString().substring(0, 8);

        var created = resourceRequestService.create(new CreateResourceRequest(
                ResourceType.KAFKA_TOPIC,
                resourceName,
                ResourceEnvironment.DEV,
                1,
                Instant.now().plus(30, ChronoUnit.DAYS),
                "Needed for payment service integration testing",
                false
        ), developer.getId());

        assertThat(created.status()).isEqualTo(ResourceRequestStatus.PENDING_APPROVAL);
        var reservedQuota = teamQuotaRepository.findByTeamIdAndResourceType(developer.getTeam().getId(), ResourceType.KAFKA_TOPIC).orElseThrow();
        assertThat(reservedQuota.getReservedValue()).isGreaterThanOrEqualTo(1);

        var approved = resourceRequestService.approve(created.id(), lead.getId(), "Looks good");
        assertThat(approved.status()).isEqualTo(ResourceRequestStatus.APPROVED);

        var task = provisioningTaskRepository.findFirstByRequestIdOrderByCreatedAtDesc(created.id()).orElseThrow();
        OutboxEvent event = provisionRequestedEvent(task.getId());
        ProvisionRequestedEvent payload = objectMapper.readValue(event.getPayload(), ProvisionRequestedEvent.class);

        provisioningWorker.handle(event.getEventId(), payload);
        provisioningWorker.handle(event.getEventId(), payload);

        var finalRequest = resourceRequestRepository.findById(created.id()).orElseThrow();
        var finalTask = provisioningTaskRepository.findById(task.getId()).orElseThrow();
        var instance = resourceInstanceRepository.findByRequestId(created.id()).orElseThrow();
        var finalQuota = teamQuotaRepository.findByTeamIdAndResourceType(developer.getTeam().getId(), ResourceType.KAFKA_TOPIC).orElseThrow();

        assertThat(finalRequest.getStatus()).isEqualTo(ResourceRequestStatus.ACTIVE);
        assertThat(finalTask.getStatus()).isEqualTo(ProvisioningTaskStatus.SUCCEEDED);
        assertThat(instance.getEndpoint()).contains(resourceName);
        assertThat(finalQuota.getReservedValue()).isEqualTo(reservedQuota.getReservedValue() - 1);
        assertThat(finalQuota.getUsedValue()).isGreaterThanOrEqualTo(1);
        assertThat(processedEventRepository.existsByEventIdAndConsumerName(
                event.getEventId(),
                ProvisioningWorkflowService.PROVISIONING_CONSUMER
        )).isTrue();
    }

    @Test
    void provisioningFailureRetriesThenReleasesReservedQuota() throws Exception {
        var developer = userAccountRepository.findByEmail("developer@resourceops.dev").orElseThrow();
        var lead = userAccountRepository.findByEmail("lead@resourceops.dev").orElseThrow();
        String resourceName = "fail-topic-" + UUID.randomUUID().toString().substring(0, 8);
        long baselineReserved = teamQuotaRepository
                .findByTeamIdAndResourceType(developer.getTeam().getId(), ResourceType.KAFKA_TOPIC)
                .orElseThrow()
                .getReservedValue();

        var created = resourceRequestService.create(new CreateResourceRequest(
                ResourceType.KAFKA_TOPIC,
                resourceName,
                ResourceEnvironment.DEV,
                1,
                Instant.now().plus(30, ChronoUnit.DAYS),
                "Failure-path test",
                false
        ), developer.getId());
        resourceRequestService.approve(created.id(), lead.getId(), "Approve failure-path test");
        var task = provisioningTaskRepository.findFirstByRequestIdOrderByCreatedAtDesc(created.id()).orElseThrow();

        for (int i = 0; i < 3; i++) {
            OutboxEvent event = nextUnprocessedProvisionEvent(task.getId());
            provisioningWorker.handle(event.getEventId(), objectMapper.readValue(event.getPayload(), ProvisionRequestedEvent.class));
        }

        var finalTask = provisioningTaskRepository.findById(task.getId()).orElseThrow();
        var finalRequest = resourceRequestRepository.findById(created.id()).orElseThrow();
        var quota = teamQuotaRepository.findByTeamIdAndResourceType(developer.getTeam().getId(), ResourceType.KAFKA_TOPIC).orElseThrow();

        assertThat(finalTask.getStatus()).isEqualTo(ProvisioningTaskStatus.FAILED);
        assertThat(finalTask.getRetryCount()).isEqualTo(3);
        assertThat(finalRequest.getStatus()).isEqualTo(ResourceRequestStatus.PROVISION_FAILED);
        assertThat(quota.getReservedValue()).isEqualTo(baselineReserved);
    }

    private OutboxEvent provisionRequestedEvent(Long taskId) {
        return outboxEventRepository.findByAggregateTypeAndAggregateIdOrderByCreatedAtAsc("PROVISIONING_TASK", taskId).stream()
                .filter(event -> event.getEventType().equals(KafkaTopics.PROVISION_REQUESTED))
                .findFirst()
                .orElseThrow();
    }

    private OutboxEvent nextUnprocessedProvisionEvent(Long taskId) {
        return outboxEventRepository.findByAggregateTypeAndAggregateIdOrderByCreatedAtAsc("PROVISIONING_TASK", taskId).stream()
                .filter(event -> event.getEventType().equals(KafkaTopics.PROVISION_REQUESTED))
                .filter(event -> !processedEventRepository.existsByEventIdAndConsumerName(
                        event.getEventId(),
                        ProvisioningWorkflowService.PROVISIONING_CONSUMER
                ))
                .max(Comparator.comparing(OutboxEvent::getCreatedAt))
                .orElseThrow();
    }
}
