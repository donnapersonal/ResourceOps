package com.resourceops.provisioning.provisioner;

import com.resourceops.common.enums.ResourceType;
import com.resourceops.resource.entity.ResourceInstance;
import com.resourceops.resource.entity.ResourceRequest;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;
import software.amazon.awssdk.regions.Region;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.BucketAlreadyOwnedByYouException;
import software.amazon.awssdk.services.s3.model.CreateBucketRequest;
import software.amazon.awssdk.services.s3.model.DeleteBucketRequest;
import software.amazon.awssdk.services.s3.model.NoSuchBucketException;
import software.amazon.awssdk.services.s3.model.Tag;
import software.amazon.awssdk.services.s3.model.Tagging;

@Component
@ConditionalOnProperty(prefix = "resourceops.provisioning", name = "mode", havingValue = "real")
public class RealStorageBucketProvisioner implements ResourceProvisioner {

    private final S3Client s3Client;
    private final String bucketPrefix;

    public RealStorageBucketProvisioner(
            @Value("${resourceops.provisioning.storage.region:us-east-1}") String region,
            @Value("${resourceops.provisioning.storage.bucket-prefix:resourceops}") String bucketPrefix
    ) {
        this.s3Client = S3Client.builder().region(Region.of(region)).build();
        this.bucketPrefix = bucketPrefix;
    }

    @Override
    public ResourceType getType() {
        return ResourceType.STORAGE_BUCKET;
    }

    @Override
    public ProvisionResult provision(ResourceRequest request, String idempotencyKey) {
        String bucketName = bucketName(request);
        try {
            s3Client.createBucket(CreateBucketRequest.builder().bucket(bucketName).build());
        } catch (BucketAlreadyOwnedByYouException ignored) {
            // Idempotent success: deterministic bucket already exists in this account.
        }
        s3Client.putBucketTagging(builder -> builder
                .bucket(bucketName)
                .tagging(Tagging.builder()
                        .tagSet(
                                Tag.builder().key("managed-by").value("resourceops").build(),
                                Tag.builder().key("request-id").value(String.valueOf(request.getId())).build(),
                                Tag.builder().key("team-id").value(String.valueOf(request.getTeam().getId())).build(),
                                Tag.builder().key("idempotency-key").value(idempotencyKey).build()
                        )
                        .build()));
        return ProvisionResult.of("s3://" + bucketName);
    }

    @Override
    public ProvisionResult deprovision(ResourceInstance resource, String idempotencyKey) {
        String bucketName = resource.getEndpoint().replace("s3://", "");
        try {
            s3Client.deleteBucket(DeleteBucketRequest.builder().bucket(bucketName).build());
        } catch (NoSuchBucketException ignored) {
            // Idempotent success: bucket already removed.
        }
        return ProvisionResult.of(resource.getEndpoint());
    }

    private String bucketName(ResourceRequest request) {
        return (bucketPrefix + "-" + request.getTeam().getId() + "-" + request.getResourceName())
                .replace("_", "-")
                .replace(".", "-");
    }
}
