package com.resourceops.provisioning.provisioner;

import java.util.Map;

public record ProvisionResult(
        String endpoint,
        Map<String, String> metadata
) {
    public static ProvisionResult of(String endpoint) {
        return new ProvisionResult(endpoint, Map.of());
    }
}
