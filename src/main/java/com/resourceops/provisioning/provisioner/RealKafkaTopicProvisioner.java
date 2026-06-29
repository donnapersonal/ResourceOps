package com.resourceops.provisioning.provisioner;

import com.resourceops.common.enums.ResourceType;
import com.resourceops.resource.entity.ResourceInstance;
import com.resourceops.resource.entity.ResourceRequest;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.apache.kafka.common.errors.TopicExistsException;
import org.apache.kafka.common.errors.UnknownTopicOrPartitionException;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Map;
import java.util.concurrent.ExecutionException;

@Component
@ConditionalOnProperty(prefix = "resourceops.provisioning", name = "mode", havingValue = "real")
public class RealKafkaTopicProvisioner implements ResourceProvisioner {

    private final KafkaAdmin kafkaAdmin;
    private final int partitions;
    private final short replicationFactor;
    private final String bootstrapServers;

    public RealKafkaTopicProvisioner(
            KafkaAdmin kafkaAdmin,
            @Value("${resourceops.provisioning.kafka.partitions:6}") int partitions,
            @Value("${resourceops.provisioning.kafka.replication-factor:1}") short replicationFactor,
            @Value("${spring.kafka.bootstrap-servers}") String bootstrapServers
    ) {
        this.kafkaAdmin = kafkaAdmin;
        this.partitions = partitions;
        this.replicationFactor = replicationFactor;
        this.bootstrapServers = bootstrapServers;
    }

    @Override
    public ResourceType getType() {
        return ResourceType.KAFKA_TOPIC;
    }

    @Override
    public ProvisionResult provision(ResourceRequest request, String idempotencyKey) {
        try (AdminClient adminClient = AdminClient.create(kafkaAdmin.getConfigurationProperties())) {
            NewTopic topic = new NewTopic(request.getResourceName(), partitions, replicationFactor)
                    .configs(Map.of(
                            "cleanup.policy", "delete",
                            "retention.ms", String.valueOf(7L * 24L * 60L * 60L * 1000L)
                    ));
            adminClient.createTopics(List.of(topic)).all().get();
            return ProvisionResult.of(endpoint(request.getResourceName()));
        } catch (ExecutionException ex) {
            if (ex.getCause() instanceof TopicExistsException) {
                return ProvisionResult.of(endpoint(request.getResourceName()));
            }
            throw new IllegalStateException("Kafka topic provisioning failed", ex.getCause());
        } catch (Exception ex) {
            throw new IllegalStateException("Kafka topic provisioning failed", ex);
        }
    }

    @Override
    public ProvisionResult deprovision(ResourceInstance resource, String idempotencyKey) {
        try (AdminClient adminClient = AdminClient.create(kafkaAdmin.getConfigurationProperties())) {
            adminClient.deleteTopics(List.of(resource.getResourceName())).all().get();
            return ProvisionResult.of(resource.getEndpoint());
        } catch (ExecutionException ex) {
            if (ex.getCause() instanceof UnknownTopicOrPartitionException) {
                return ProvisionResult.of(resource.getEndpoint());
            }
            throw new IllegalStateException("Kafka topic deprovisioning failed", ex.getCause());
        } catch (Exception ex) {
            throw new IllegalStateException("Kafka topic deprovisioning failed", ex);
        }
    }

    private String endpoint(String topicName) {
        return "kafka://" + bootstrapServers + "/topics/" + topicName;
    }
}
