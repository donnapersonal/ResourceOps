package com.resourceops.provisioning.provisioner;

import com.resourceops.resource.entity.ResourceInstance;
import com.resourceops.resource.entity.ResourceRequest;

import java.util.Locale;

abstract class AbstractSimulatedProvisioner implements ResourceProvisioner {

    @Override
    public ProvisionResult provision(ResourceRequest request, String idempotencyKey) {
        failFastForDemo(request.getResourceName());
        return ProvisionResult.of(endpointFor(request));
    }

    @Override
    public ProvisionResult deprovision(ResourceInstance resource, String idempotencyKey) {
        return ProvisionResult.of(resource.getEndpoint());
    }

    protected abstract String endpointFor(ResourceRequest request);

    private void failFastForDemo(String resourceName) {
        if (resourceName.toLowerCase(Locale.ROOT).contains("fail")) {
            throw new IllegalStateException("Simulated provisioner failure for resource name: " + resourceName);
        }
    }
}
