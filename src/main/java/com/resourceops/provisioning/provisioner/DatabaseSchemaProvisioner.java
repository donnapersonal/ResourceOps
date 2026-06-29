package com.resourceops.provisioning.provisioner;

import com.resourceops.common.enums.ResourceType;
import com.resourceops.resource.entity.ResourceRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "resourceops.provisioning", name = "mode", havingValue = "simulated", matchIfMissing = true)
public class DatabaseSchemaProvisioner extends AbstractSimulatedProvisioner {

    @Override
    public ResourceType getType() {
        return ResourceType.DATABASE_SCHEMA;
    }

    @Override
    protected String endpointFor(ResourceRequest request) {
        return "jdbc:postgresql://db.dev.internal:5432/" + request.getTeam().getName().toLowerCase() + "?schema=" + request.getResourceName();
    }
}
