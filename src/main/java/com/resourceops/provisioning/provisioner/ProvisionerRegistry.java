package com.resourceops.provisioning.provisioner;

import com.resourceops.common.enums.ResourceType;
import com.resourceops.common.exception.ApiException;
import com.resourceops.common.exception.ErrorCode;
import org.springframework.stereotype.Component;

import java.util.EnumMap;
import java.util.List;
import java.util.Map;

@Component
public class ProvisionerRegistry {

    private final Map<ResourceType, ResourceProvisioner> provisioners = new EnumMap<>(ResourceType.class);

    public ProvisionerRegistry(List<ResourceProvisioner> provisioners) {
        for (ResourceProvisioner provisioner : provisioners) {
            this.provisioners.put(provisioner.getType(), provisioner);
        }
    }

    public ResourceProvisioner get(ResourceType resourceType) {
        ResourceProvisioner provisioner = provisioners.get(resourceType);
        if (provisioner == null) {
            throw new ApiException(ErrorCode.BAD_REQUEST, "No provisioner registered for resource type: " + resourceType);
        }
        return provisioner;
    }
}
