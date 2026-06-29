package com.resourceops.provisioning.worker;

import com.resourceops.kafka.event.DeprovisionRequestedEvent;
import com.resourceops.provisioning.service.ProvisioningWorkflowService;
import org.springframework.stereotype.Component;

@Component
public class DeprovisioningWorker {

    private final ProvisioningWorkflowService provisioningWorkflowService;

    public DeprovisioningWorker(ProvisioningWorkflowService provisioningWorkflowService) {
        this.provisioningWorkflowService = provisioningWorkflowService;
    }

    public void handle(String eventId, DeprovisionRequestedEvent event) {
        provisioningWorkflowService.handleDeprovisionRequested(eventId, event);
    }
}
