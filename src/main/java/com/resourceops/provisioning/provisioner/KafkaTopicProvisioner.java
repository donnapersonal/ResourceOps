package com.resourceops.provisioning.provisioner;

import com.resourceops.common.enums.ResourceType;
import com.resourceops.resource.entity.ResourceRequest;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "resourceops.provisioning", name = "mode", havingValue = "simulated", matchIfMissing = true)
public class KafkaTopicProvisioner extends AbstractSimulatedProvisioner {

    @Override
    public ResourceType getType() {
        return ResourceType.KAFKA_TOPIC;
    }

    @Override
    protected String endpointFor(ResourceRequest request) {
        return "kafka://shared-dev-cluster/topics/" + request.getResourceName();
    }
}
