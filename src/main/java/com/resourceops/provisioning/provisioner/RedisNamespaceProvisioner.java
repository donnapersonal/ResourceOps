package com.resourceops.provisioning.provisioner;

import com.resourceops.common.enums.ResourceType;
import com.resourceops.resource.entity.ResourceRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "resourceops.provisioning", name = "mode", havingValue = "simulated", matchIfMissing = true)
public class RedisNamespaceProvisioner extends AbstractSimulatedProvisioner {

    @Override
    public ResourceType getType() {
        return ResourceType.REDIS_NAMESPACE;
    }

    @Override
    protected String endpointFor(ResourceRequest request) {
        return "redis://redis.dev.internal:6379/0?namespace=" + request.getResourceName();
    }
}
