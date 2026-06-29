package com.resourceops.security;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.resourceops.common.enums.ResourceEnvironment;
import com.resourceops.common.enums.ResourceType;
import com.resourceops.resource.dto.CreateResourceRequest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.AutoConfigureMockMvc;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.web.servlet.MockMvc;

import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import java.util.UUID;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@ActiveProfiles("test")
class SecurityIntegrationTest {

    private final MockMvc mockMvc;
    private final ObjectMapper objectMapper;

    @Autowired
    SecurityIntegrationTest(MockMvc mockMvc, ObjectMapper objectMapper) {
        this.mockMvc = mockMvc;
        this.objectMapper = objectMapper;
    }

    @Test
    void teamLeadCannotApproveAnotherTeamsRequest() throws Exception {
        String developerToken = login("developer@resourceops.dev", "password123");
        String analyticsLeadToken = login("analytics-lead@resourceops.dev", "password123");
        String paymentLeadToken = login("lead@resourceops.dev", "password123");

        var createRequest = new CreateResourceRequest(
                ResourceType.KAFKA_TOPIC,
                "rbac-topic-" + UUID.randomUUID().toString().substring(0, 8),
                ResourceEnvironment.DEV,
                1,
                Instant.now().plus(30, ChronoUnit.DAYS),
                "RBAC resource-level authorization test",
                false
        );

        String createResponse = mockMvc.perform(post("/api/resource-requests")
                        .header("Authorization", bearer(developerToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(createRequest)))
                .andExpect(status().isCreated())
                .andReturn()
                .getResponse()
                .getContentAsString();
        long requestId = objectMapper.readTree(createResponse).get("id").asLong();

        mockMvc.perform(post("/api/resource-requests/{requestId}/approve", requestId)
                        .header("Authorization", bearer(analyticsLeadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isForbidden());

        mockMvc.perform(post("/api/resource-requests/{requestId}/approve", requestId)
                        .header("Authorization", bearer(paymentLeadToken))
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isOk());
    }

    private String login(String email, String password) throws Exception {
        String response = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(objectMapper.writeValueAsString(Map.of("email", email, "password", password))))
                .andExpect(status().isOk())
                .andReturn()
                .getResponse()
                .getContentAsString();
        JsonNode node = objectMapper.readTree(response);
        return node.get("accessToken").asText();
    }

    private String bearer(String token) {
        return "Bearer " + token;
    }
}
