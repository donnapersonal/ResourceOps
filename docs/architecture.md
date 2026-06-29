# Architecture

## Problem

Engineering teams frequently need development resources such as Kafka topics, database schemas, Redis namespaces, and storage buckets. In many organizations this starts as Jira tickets or Slack requests, which creates slow turnaround, weak auditability, inconsistent approvals, quota drift, duplicate resources, and poor failure recovery.

ResourceOps standardizes the workflow:

1. Developer submits a request.
2. The platform validates resource name, team ownership, and quota.
3. Team lead or elevated approver approves the request.
4. A provisioning task and outbox event are committed atomically.
5. Kafka workers provision the resource asynchronously.
6. Audit logs and resource state reflect each important operation.

## Module Boundaries

| Module | Responsibility |
| --- | --- |
| `auth` | JWT login, password authentication, stateless security filter, user principal, resource-level authorization |
| `resource` | request APIs, request lifecycle, resource instance deprovision flow |
| `approval` | policy rules and ordered approval-step persistence for team lead, platform admin, and security admin approval |
| `quota` | reserved/used quota accounting and concurrency-safe quota mutation |
| `provisioning` | provisioning task lifecycle, async workers, provisioner strategy |
| `outbox` | durable event records and retryable publisher |
| `kafka` | event contracts, topic constants, Kafka publisher/listeners |
| `kafka.dlq` | durable DLQ records, replay, and resolution APIs |
| `audit` | immutable audit log writes and queries |
| `cleanup` | expiration scan and deprovision event generation |

## Request Lifecycle

```mermaid
stateDiagram-v2
    [*] --> DRAFT
    DRAFT --> SUBMITTED
    SUBMITTED --> PENDING_APPROVAL
    PENDING_APPROVAL --> APPROVED
    PENDING_APPROVAL --> PENDING_PLATFORM_APPROVAL
    PENDING_APPROVAL --> PENDING_SECURITY_APPROVAL
    PENDING_PLATFORM_APPROVAL --> APPROVED
    PENDING_SECURITY_APPROVAL --> APPROVED
    PENDING_APPROVAL --> REJECTED
    APPROVED --> PROVISIONING
    PROVISIONING --> ACTIVE
    PROVISIONING --> PROVISION_FAILED
    PROVISION_FAILED --> APPROVED
    ACTIVE --> EXPIRED
    ACTIVE --> DEPROVISIONING
    EXPIRED --> DEPROVISIONING
    DEPROVISIONING --> DELETED
```

Invalid transitions such as `REJECTED -> ACTIVE`, `DELETED -> PROVISIONING`, and `ACTIVE -> APPROVED` are rejected by `ResourceRequestStateMachine`.

## Transaction Boundaries

### Create/Submit Request

One local transaction:

- Insert `resource_requests`.
- Reserve quota in `team_quotas`.
- Insert `quota_reservations`.
- Insert audit logs.
- Insert outbox event `resource.request.submitted`.

### Approve Request

One local transaction:

- Update the current `approval_steps` row.
- Move request to the next pending approval state, or to `APPROVED`.
- Insert `provisioning_tasks` only after all approval steps are complete.
- Insert audit logs.
- Insert outbox event `resource.provision.requested`.

Approval requirements are persisted instead of being derived only from the request status. This supports real multi-party governance and gives auditors a row-level approval history.

### Provision Success

One local transaction after the worker provisions the resource:

- Update task to `SUCCEEDED`.
- Insert/update `resource_instances`.
- Update request to `ACTIVE`.
- Convert quota `reserved -> used`.
- Insert `processed_events`.
- Insert audit logs.
- Insert outbox event `resource.provision.succeeded`.

### Provision Failure

If retry count is below max:

- Update task to `RETRYING`.
- Insert a new outbox `resource.provision.requested` event.
- Mark the current event as processed.

If retry count is exhausted:

- Update task to `FAILED`.
- Update request to `PROVISION_FAILED`.
- Release reserved quota.
- Insert outbox event `resource.provision.failed`.
- Insert `dlq_events` record.
- Insert outbox event to `resource.provision.dlq`.
- Mark the current event as processed.

## Transactional Outbox

The business services do not publish Kafka messages directly. They write `outbox_events` in the same transaction as business state. `OutboxPublisher` scans pending records and publishes them to Kafka with retry.

This avoids the dual-write failure cases:

- Database committed but Kafka publish failed.
- Kafka event sent but database transaction rolled back.

## Idempotency

Kafka delivers messages at least once, so workers must tolerate duplicates.

ResourceOps uses:

- `processed_events(event_id, consumer_name)` unique constraint.
- Deterministic idempotency keys such as `resource-request-{requestId}`.
- Unique resource instance constraint on `(team_id, resource_type, resource_name)`.
- Idempotent provisioner behavior: if a deterministic external resource already exists, production adapters can return success and repair DB state.

## Quota Model

Quota uses three values:

- `limit_value`: team quota limit for a resource type.
- `used_value`: successfully provisioned resources/capacity.
- `reserved_value`: approved or submitted capacity not yet provisioned.

Availability rule:

```text
used + reserved + requested <= limit
```

`TeamQuota` has a JPA `@Version` field and the repository uses a write lock for quota mutation. This is intentionally stricter than a read-only check because quota rows are high-contention rows in real internal platforms.

## Security Model

Authentication is JWT-based. Authorization is two-layered:

- RBAC: broad role capabilities.
- Resource-level authorization: team ownership and request/resource identity checks.

Examples:

- `DEVELOPER`: create requests, view own/team requests.
- `TEAM_LEAD`: approve/reject own team requests only.
- `PLATFORM_ADMIN`: manage quotas, retry failed tasks, deprovision resources.
- `AUDITOR`: read audit logs and resource state.
- `SECURITY_ADMIN`: approve sensitive requests.

## Provisioner Extensibility

`ResourceProvisioner` is a strategy interface:

```java
ResourceType getType();
ProvisionResult provision(ResourceRequest request, String idempotencyKey);
ProvisionResult deprovision(ResourceInstance resource, String idempotencyKey);
```

Current implementations are deterministic simulated adapters:

- `KafkaTopicProvisioner`
- `DatabaseSchemaProvisioner`
- `RedisNamespaceProvisioner`
- `StorageBucketProvisioner`

The codebase includes both simulated local adapters and production-mode adapters:

| Resource Type | Simulated Adapter | Production Adapter | External API |
| --- | --- | --- | --- |
| `KAFKA_TOPIC` | `KafkaTopicProvisioner` | `RealKafkaTopicProvisioner` | Kafka AdminClient `createTopics` / `deleteTopics` |
| `DATABASE_SCHEMA` | `DatabaseSchemaProvisioner` | `RealDatabaseSchemaProvisioner` | JDBC `CREATE SCHEMA IF NOT EXISTS` / `DROP SCHEMA` |
| `REDIS_NAMESPACE` | `RedisNamespaceProvisioner` | `RealRedisNamespaceProvisioner` | `StringRedisTemplate` namespace metadata |
| `STORAGE_BUCKET` | `StorageBucketProvisioner` | `RealStorageBucketProvisioner` | AWS SDK v2 S3 create/delete/tag bucket |

Default local mode uses simulated adapters. Production profile sets `resourceops.provisioning.mode=real`.

## DLQ and Replay

Final provisioning or deprovisioning failures are captured in `dlq_events` and published to a DLQ topic:

- `resource.provision.dlq`
- `resource.deprovision.dlq`

Platform admins can inspect open DLQ events and replay them. Replay creates a new outbox event with the original payload and original topic. This preserves the same outbox reliability guarantees as normal business events.

## Observability

ResourceOps adds:

- `X-Correlation-Id` request propagation.
- MDC logging with `correlationId`.
- Micrometer counters for outbox publication, provisioning success/failure/retry, and DLQ creation.
- Prometheus metrics through `/actuator/prometheus`.

Important production metrics:

- `resourceops.outbox.published`
- `resourceops.outbox.publish.failed`
- `resourceops.provisioning.succeeded`
- `resourceops.provisioning.failed`
- `resourceops.provisioning.retry`
- `resourceops.dlq.created`

## Future Extensions

- DLQ dashboard and replay UI.
- Reconciliation job comparing DB state against external resource state.
- Cost-based or department-level quota.
- Prometheus alerting for provisioning failure rate and outbox lag.
- Additional provisioners: Kubernetes namespace, Elasticsearch index, feature flag project, sandbox environment.
