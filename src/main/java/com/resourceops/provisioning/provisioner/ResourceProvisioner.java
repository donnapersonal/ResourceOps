package com.resourceops.provisioning.provisioner;

import com.resourceops.common.enums.ResourceType;
import com.resourceops.resource.entity.ResourceInstance;
import com.resourceops.resource.entity.ResourceRequest;

public interface ResourceProvisioner {

    /**
     * Each implementation adapts one resource type. Production adapters can wrap Kafka Admin,
     * database, Redis, or cloud SDK clients without changing request/approval workflow code.
     */
    ResourceType getType();

    ProvisionResult provision(ResourceRequest request, String idempotencyKey);

    ProvisionResult deprovision(ResourceInstance resource, String idempotencyKey);
}
