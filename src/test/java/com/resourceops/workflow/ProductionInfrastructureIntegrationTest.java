package com.resourceops.workflow;

import com.resourceops.common.enums.ResourceEnvironment;
import com.resourceops.common.enums.ResourceType;
import com.resourceops.kafka.event.KafkaTopics;
import com.resourceops.resource.dto.CreateResourceRequest;
import com.resourceops.resource.service.ResourceRequestService;
import com.resourceops.user.repository.UserAccountRepository;
import org.apache.kafka.clients.admin.AdminClient;
import org.apache.kafka.clients.admin.NewTopic;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.condition.EnabledIfEnvironmentVariable;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.kafka.core.KafkaAdmin;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.testcontainers.containers.KafkaContainer;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.utility.DockerImageName;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@Testcontainers(disabledWithoutDocker = true)
@EnabledIfEnvironmentVariable(named = "RESOURCEOPS_RUN_TESTCONTAINERS", matches = "true")
class ProductionInfrastructureIntegrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16-alpine")
            .withDatabaseName("resourceops")
            .withUsername("resourceops")
            .withPassword("resourceops");

    @Container
    static final KafkaContainer KAFKA = new KafkaContainer(DockerImageName.parse("confluentinc/cp-kafka:7.7.1"));

    private final ResourceRequestService resourceRequestService;
    private final UserAccountRepository userAccountRepository;
    private final KafkaAdmin kafkaAdmin;

    @Autowired
    ProductionInfrastructureIntegrationTest(
            ResourceRequestService resourceRequestService,
            UserAccountRepository userAccountRepository,
            KafkaAdmin kafkaAdmin
    ) {
        this.resourceRequestService = resourceRequestService;
        this.userAccountRepository = userAccountRepository;
        this.kafkaAdmin = kafkaAdmin;
    }

    @DynamicPropertySource
    static void properties(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", POSTGRES::getJdbcUrl);
        registry.add("spring.datasource.username", POSTGRES::getUsername);
        registry.add("spring.datasource.password", POSTGRES::getPassword);
        registry.add("spring.datasource.driver-class-name", POSTGRES::getDriverClassName);
        registry.add("spring.kafka.bootstrap-servers", KAFKA::getBootstrapServers);
        registry.add("resourceops.kafka.enabled", () -> "true");
        registry.add("resourceops.kafka.consumers-enabled", () -> "false");
        registry.add("resourceops.outbox.enabled", () -> "false");
        registry.add("resourceops.cleanup.enabled", () -> "false");
    }

    @Test
    void bootsAgainstPostgresAndCanReachKafka() throws Exception {
        var developer = userAccountRepository.findByEmail("developer@resourceops.dev").orElseThrow();
        var created = resourceRequestService.create(new CreateResourceRequest(
                ResourceType.KAFKA_TOPIC,
                "tc-topic-" + UUID.randomUUID().toString().substring(0, 8),
                ResourceEnvironment.DEV,
                1,
                Instant.now().plus(30, ChronoUnit.DAYS),
                "PostgreSQL and Kafka Testcontainers smoke test",
                false
        ), developer.getId());

        try (AdminClient admin = AdminClient.create(kafkaAdmin.getConfigurationProperties())) {
            admin.createTopics(List.of(new NewTopic(KafkaTopics.PROVISION_DLQ, 1, (short) 1))).all().get();
            assertThat(admin.listTopics().names().get()).contains(KafkaTopics.PROVISION_DLQ);
        }
        assertThat(created.id()).isNotNull();
    }
}
