# Runbook

## Local Modes

### Fast Local Mode

Uses H2 and disables Kafka connection attempts:

```bash
RESOURCEOPS_KAFKA_ENABLED=false RESOURCEOPS_KAFKA_CONSUMERS_ENABLED=false mvn spring-boot:run
```

This is best for API exploration, Swagger, and security testing.

### Docker Integration Mode

Starts PostgreSQL, Kafka, Redis, and Kafka UI:

```bash
docker compose up -d
mvn spring-boot:run -Dspring-boot.run.profiles=docker
```

Kafka UI is available at `http://localhost:8081`.

## Health Checks

```bash
curl http://localhost:8080/actuator/health
```

Swagger:

```text
http://localhost:8080/swagger-ui.html
```

## Operational Tables

| Table | Purpose |
| --- | --- |
| `resource_requests` | Business request lifecycle |
| `team_quotas` | Quota limit, used, reserved, optimistic version |
| `quota_reservations` | Per-request reserved quota tracking |
| `provisioning_tasks` | Async execution state and retry count |
| `resource_instances` | Successfully provisioned resource metadata |
| `approval_steps` | Ordered multi-party approval records |
| `outbox_events` | Durable events waiting for Kafka publication |
| `processed_events` | Idempotency ledger for Kafka consumers |
| `dlq_events` | Failed async work items available for replay |
| `audit_logs` | Immutable operation history |

## Kafka Topics

| Topic | Producer | Consumer | Purpose |
| --- | --- | --- | --- |
| `resource.request.submitted` | Request service/outbox | Notification consumer placeholder | Notify approvers |
| `resource.provision.requested` | Approval flow/outbox | Provisioning worker | Trigger async provisioning |
| `resource.provision.succeeded` | Provisioning worker/outbox | Notification consumer placeholder | Notify requester |
| `resource.provision.failed` | Provisioning worker/outbox | Alert consumer placeholder | Alert platform admins |
| `resource.provision.dlq` | Provisioning worker/outbox | DLQ monitor | Store exhausted failures |
| `resource.deprovision.requested` | Cleanup/manual deprovision/outbox | Deprovisioning worker | Cleanup expired/manual resources |
| `resource.deprovision.dlq` | Deprovisioning worker/outbox | DLQ monitor | Store deprovision failures |

## Common Failure Scenarios

### Database committed but Kafka publish failed

Expected state:

- Business rows are committed.
- `outbox_events.status = PENDING` or `FAILED`.
- `retry_count` increases on each publish attempt.

Action:

1. Check Kafka broker availability.
2. Inspect `outbox_events.last_error`.
3. Restart app or wait for scheduled publisher.
4. If max attempts are exhausted, reset status to `PENDING` after fixing broker/root cause.

### Kafka message consumed twice

Expected state:

- First delivery inserts `processed_events(event_id, consumer_name)`.
- Duplicate delivery exits early.
- Unique resource constraints prevent duplicate external resource records.

Action:

- No manual action required unless external provisioner is not idempotent.

### Provisioning keeps failing

Expected state:

- Task moves `RUNNING -> RETRYING`.
- New `resource.provision.requested` outbox events are created until max retry.
- After max retry, task becomes `FAILED`, request becomes `PROVISION_FAILED`, reserved quota is released.

Action:

1. Inspect `provisioning_tasks.last_error`.
2. Inspect `GET /api/dlq-events`.
3. Fix external system or request data.
4. Use `POST /api/dlq-events/{id}/replay` or `POST /api/provisioning-tasks/{taskId}/retry` as platform admin.

### Quota exceeded

Expected state:

- Request creation/submission returns `409 QUOTA_EXCEEDED`.
- No quota reservation should remain for the failed request.

Action:

1. Check `GET /api/teams/{teamId}/quotas`.
2. Reduce requested amount, deprovision old resources, or update quota as platform admin.

### Expired resources not cleaned

Expected state:

- `ExpirationCleanupJob` scans active instances whose `expires_at < now`.
- It enqueues `resource.deprovision.requested` outbox events.

Action:

1. Confirm `resourceops.cleanup.enabled=true`.
2. Check expired rows in `resource_instances`.
3. Check pending outbox events for `resource.deprovision.requested`.
4. Check Kafka and deprovisioning listener logs.

## Useful SQL

Pending outbox:

```sql
select event_id, event_type, topic, status, retry_count, last_error, created_at
from outbox_events
order by created_at desc;
```

Quota posture:

```sql
select t.name, q.resource_type, q.limit_value, q.used_value, q.reserved_value,
       q.limit_value - q.used_value - q.reserved_value as available
from team_quotas q
join teams t on t.id = q.team_id
order by t.name, q.resource_type;
```

Failed tasks:

```sql
select pt.id, pt.request_id, pt.resource_type, pt.status, pt.retry_count, pt.last_error
from provisioning_tasks pt
where pt.status = 'FAILED'
order by pt.updated_at desc;
```

Audit trail for a request:

```sql
select action, old_status, new_status, reason, created_at
from audit_logs
where target_type = 'RESOURCE_REQUEST' and target_id = :request_id
order by created_at;
```

Open DLQ:

```sql
select id, original_topic, aggregate_type, aggregate_id, error_message, replay_count, created_at
from dlq_events
where status = 'OPEN'
order by created_at desc;
```

Approval chain:

```sql
select request_id, sequence_order, approver_role, status, approver_id, decided_at
from approval_steps
where request_id = :request_id
order by sequence_order;
```

## Metrics Worth Tracking

- Outbox pending count and max outbox age.
- Provisioning success/failure rate.
- Retry count by resource type.
- Provisioning latency from approval to active resource.
- Quota utilization by team/resource type.
- Expired active resource count.
- Authorization denial count by endpoint.
- DLQ open count and replay count.
- Approval latency by step role.

## Production Provisioner Mode

Default:

```yaml
resourceops:
  provisioning:
    mode: simulated
```

Production:

```yaml
resourceops:
  provisioning:
    mode: real
```

Real mode adapters:

- Kafka AdminClient creates/deletes topics.
- JDBC creates/drops database schemas.
- RedisTemplate registers/deletes namespace metadata keys.
- AWS SDK S3 creates/deletes/tags buckets.

## Production Hardening Notes

- Move JWT secret to a managed secret store.
- Add Kafka topic provisioning and ACLs through infrastructure automation.
- Add DLQ topics and replay workflow.
- Add reconciliation between DB state and actual external resource state.
- Add explicit approval-step table for complex multi-approver governance.
- Add rate limiting for request creation.
- Add structured logging with correlation IDs.
- Add Prometheus dashboards and alert rules.
