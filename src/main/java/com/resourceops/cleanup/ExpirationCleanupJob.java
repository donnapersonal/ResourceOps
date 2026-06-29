package com.resourceops.cleanup;

import com.resourceops.common.enums.ResourceInstanceStatus;
import com.resourceops.resource.repository.ResourceInstanceRepository;
import com.resourceops.resource.service.ResourceInstanceService;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

import java.time.Clock;
import java.time.Instant;

@Component
@ConditionalOnProperty(prefix = "resourceops.cleanup", name = "enabled", havingValue = "true", matchIfMissing = true)
public class ExpirationCleanupJob {

    private final ResourceInstanceRepository resourceInstanceRepository;
    private final ResourceInstanceService resourceInstanceService;
    private final Clock clock;

    public ExpirationCleanupJob(
            ResourceInstanceRepository resourceInstanceRepository,
            ResourceInstanceService resourceInstanceService,
            Clock clock
    ) {
        this.resourceInstanceRepository = resourceInstanceRepository;
        this.resourceInstanceService = resourceInstanceService;
        this.clock = clock;
    }

    @Scheduled(cron = "${resourceops.cleanup.cron:0 */15 * * * *}")
    public void enqueueExpiredResources() {
        var expired = resourceInstanceRepository
                .findTop100ByStatusAndExpiresAtBeforeOrderByExpiresAtAsc(ResourceInstanceStatus.ACTIVE, Instant.now(clock));
        for (var instance : expired) {
            resourceInstanceService.requestSystemDeprovision(instance.getId(), "Expiration cleanup job");
        }
    }
}
