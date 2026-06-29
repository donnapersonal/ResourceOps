package com.resourceops.kafka.event;

public final class KafkaTopics {

    public static final String REQUEST_SUBMITTED = "resource.request.submitted";
    public static final String PROVISION_REQUESTED = "resource.provision.requested";
    public static final String PROVISION_SUCCEEDED = "resource.provision.succeeded";
    public static final String PROVISION_FAILED = "resource.provision.failed";
    public static final String PROVISION_DLQ = "resource.provision.dlq";
    public static final String DEPROVISION_REQUESTED = "resource.deprovision.requested";
    public static final String DEPROVISION_DLQ = "resource.deprovision.dlq";

    private KafkaTopics() {
    }
}
