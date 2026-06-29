package com.resourceops.provisioning.provisioner;

import com.resourceops.common.enums.ResourceType;
import com.resourceops.resource.entity.ResourceInstance;
import com.resourceops.resource.entity.ResourceRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

import java.time.Instant;

@Component
@ConditionalOnProperty(prefix = "resourceops.provisioning", name = "mode", havingValue = "real")
public class RealRedisNamespaceProvisioner implements ResourceProvisioner {

    private final StringRedisTemplate redisTemplate;
    private final String redisHost;
    private final int redisPort;

    public RealRedisNamespaceProvisioner(
            StringRedisTemplate redisTemplate,
            @Value("${spring.data.redis.host:localhost}") String redisHost,
            @Value("${spring.data.redis.port:6379}") int redisPort
    ) {
        this.redisTemplate = redisTemplate;
        this.redisHost = redisHost;
        this.redisPort = redisPort;
    }

    @Override
    public ResourceType getType() {
        return ResourceType.REDIS_NAMESPACE;
    }

    @Override
    public ProvisionResult provision(ResourceRequest request, String idempotencyKey) {
        String namespaceKey = metadataKey(request.getResourceName());
        redisTemplate.opsForValue().set(namespaceKey, metadataValue(request, idempotencyKey));
        return ProvisionResult.of(endpoint(request.getResourceName()));
    }

    @Override
    public ProvisionResult deprovision(ResourceInstance resource, String idempotencyKey) {
        redisTemplate.delete(metadataKey(resource.getResourceName()));
        return ProvisionResult.of(resource.getEndpoint());
    }

    private String metadataKey(String namespace) {
        return "resourceops:namespaces:" + namespace;
    }

    private String metadataValue(ResourceRequest request, String idempotencyKey) {
        return "requestId=" + request.getId()
                + ";teamId=" + request.getTeam().getId()
                + ";idempotencyKey=" + idempotencyKey
                + ";createdAt=" + Instant.now();
    }

    private String endpoint(String namespace) {
        return "redis://" + redisHost + ":" + redisPort + "/0?namespace=" + namespace;
    }
}
