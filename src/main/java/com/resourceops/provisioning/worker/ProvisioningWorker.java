package com.resourceops.provisioning.worker;

import com.resourceops.kafka.event.ProvisionRequestedEvent;
import com.resourceops.provisioning.service.ProvisioningWorkflowService;
import org.springframework.stereotype.Component;

@Component
public class ProvisioningWorker {

    private final ProvisioningWorkflowService provisioningWorkflowService;

    public ProvisioningWorker(ProvisioningWorkflowService provisioningWorkflowService) {
        this.provisioningWorkflowService = provisioningWorkflowService;
    }

    public void handle(String eventId, ProvisionRequestedEvent event) {
        provisioningWorkflowService.handleProvisionRequested(eventId, event);
    }
}
