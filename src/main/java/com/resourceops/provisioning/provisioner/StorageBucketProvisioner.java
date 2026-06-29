package com.resourceops.provisioning.provisioner;

import com.resourceops.common.enums.ResourceType;
import com.resourceops.resource.entity.ResourceRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "resourceops.provisioning", name = "mode", havingValue = "simulated", matchIfMissing = true)
public class StorageBucketProvisioner extends AbstractSimulatedProvisioner {

    @Override
    public ResourceType getType() {
        return ResourceType.STORAGE_BUCKET;
    }

    @Override
    protected String endpointFor(ResourceRequest request) {
        return "s3://resourceops-" + request.getTeam().getId() + "-" + request.getResourceName();
    }
}
