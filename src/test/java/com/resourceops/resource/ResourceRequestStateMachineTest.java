package com.resourceops.resource;

import com.resourceops.common.enums.ResourceRequestStatus;
import com.resourceops.common.exception.ApiException;
import com.resourceops.resource.statemachine.ResourceRequestStateMachine;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ResourceRequestStateMachineTest {

    private final ResourceRequestStateMachine stateMachine = new ResourceRequestStateMachine();

    @Test
    void allowsDocumentedHappyPathTransitions() {
        assertThat(stateMachine.canTransition(ResourceRequestStatus.DRAFT, ResourceRequestStatus.SUBMITTED)).isTrue();
        assertThat(stateMachine.canTransition(ResourceRequestStatus.SUBMITTED, ResourceRequestStatus.PENDING_APPROVAL)).isTrue();
        assertThat(stateMachine.canTransition(ResourceRequestStatus.PENDING_APPROVAL, ResourceRequestStatus.APPROVED)).isTrue();
        assertThat(stateMachine.canTransition(ResourceRequestStatus.APPROVED, ResourceRequestStatus.PROVISIONING)).isTrue();
        assertThat(stateMachine.canTransition(ResourceRequestStatus.PROVISIONING, ResourceRequestStatus.ACTIVE)).isTrue();
        assertThat(stateMachine.canTransition(ResourceRequestStatus.ACTIVE, ResourceRequestStatus.EXPIRED)).isTrue();
        assertThat(stateMachine.canTransition(ResourceRequestStatus.EXPIRED, ResourceRequestStatus.DEPROVISIONING)).isTrue();
        assertThat(stateMachine.canTransition(ResourceRequestStatus.DEPROVISIONING, ResourceRequestStatus.DELETED)).isTrue();
    }

    @Test
    void rejectsInvalidEnterpriseWorkflowTransitions() {
        assertThatThrownBy(() -> stateMachine.assertTransition(ResourceRequestStatus.REJECTED, ResourceRequestStatus.ACTIVE))
                .isInstanceOf(ApiException.class)
                .hasMessageContaining("REJECTED -> ACTIVE");
        assertThat(stateMachine.canTransition(ResourceRequestStatus.DELETED, ResourceRequestStatus.PROVISIONING)).isFalse();
        assertThat(stateMachine.canTransition(ResourceRequestStatus.ACTIVE, ResourceRequestStatus.APPROVED)).isFalse();
        assertThat(stateMachine.canTransition(ResourceRequestStatus.PROVISIONING, ResourceRequestStatus.CANCELLED)).isFalse();
    }
}
