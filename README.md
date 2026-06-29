# ResourceOps

ResourceOps is an internal engineering resource provisioning and governance platform.
It replaces manual ticket-based resource requests with a secure, auditable, asynchronous workflow for Kafka topics, database schemas, Redis namespaces, and storage buckets.

This is implemented as an enterprise-style Spring Boot backend, not a toy CRUD app. The interesting parts are workflow control, quota reservation, transactional outbox, Kafka-based async provisioning, idempotent consumers, retry handling, resource-level authorization, auditability, and extensibility.

## What Is Implemented

- REST APIs for request creation, submission, approval, rejection, cancellation, task retry, quota management, audit lookup, and deprovisioning.
- JWT authentication with Spring Security.
- RBAC roles: `DEVELOPER`, `TEAM_LEAD`, `PLATFORM_ADMIN`, `AUDITOR`, `SECURITY_ADMIN`.
- Resource-level authorization: team leads approve only their own team, developers see own/team resources, platform admins retry failed tasks.
- Resource request lifecycle state machine.
- Team-level quota reservation using `used + reserved + requested <= limit`.
- Database-backed audit logs for request, quota, provisioning, retry, and deprovision actions.
- Transactional Outbox Pattern for reliable Kafka publication after local database commits.
- Kafka listeners/workers for async provisioning and deprovisioning.
- Production-mode provisioners using Kafka AdminClient, JDBC schema administration, RedisTemplate, and AWS S3 SDK.
- Idempotent consumer design using `processed_events` and unique resource constraints.
- Retry and failure handling for provisioning tasks.
- Durable DLQ storage, DLQ topics, and platform-admin replay/resolve APIs.
- Multi-step approvals persisted in `approval_steps`.
- Correlation IDs, MDC logging, Micrometer counters, and Prometheus metrics.
- Expiration cleanup scheduler for temporary resources.
- Pluggable provisioner strategy layer for supported resource types.
- Flyway-managed schema and JPA validation.
- OpenAPI/Swagger, Actuator health/metrics, Docker Compose, Dockerfile, GitHub Actions CI, and integration tests.

## Tech Stack

- Java 17 target, tested with Java 21 runtime
- Spring Boot 3.3
- Spring Web, Spring Security, Spring Data JPA, Spring Data Redis, Validation
- PostgreSQL-ready schema with H2 default local profile
- Kafka producer/listener integration
- AWS SDK v2 S3 adapter
- Flyway migrations
- JWT via JJWT
- JUnit 5, MockMvc, Spring Boot integration tests, Testcontainers PostgreSQL/Kafka smoke test
- Docker Compose for PostgreSQL, Kafka, Redis, Kafka UI

## Architecture

```mermaid
flowchart TD
    Client["Internal Portal / Postman"] --> API["Spring Boot REST API"]
    API --> Security["Spring Security JWT + RBAC + Resource Authorization"]
    Security --> Services["Application Services"]
    Services --> DB[("PostgreSQL / H2")]
    Services --> Outbox["Transactional Outbox"]
    Outbox --> Kafka["Kafka Topics"]
    Kafka --> Worker["Provisioning / Deprovisioning Workers"]
    Worker --> Provisioners["KafkaTopic / DBSchema / Redis / Storage Provisioners"]
    Worker --> DB
```

The REST API never creates external resources synchronously. It validates the request, persists workflow state, reserves quota, records audit logs, and inserts an outbox event in one local transaction. A background publisher sends committed outbox records to Kafka. Workers consume Kafka events and run idempotent provisioning logic.

## Quick Start

Run tests:

```bash
mvn test
```

Run locally with H2 and Kafka disabled:

```bash
RESOURCEOPS_KAFKA_ENABLED=false RESOURCEOPS_KAFKA_CONSUMERS_ENABLED=false mvn spring-boot:run
```

Run with Docker-backed PostgreSQL/Kafka/Redis:

```bash
docker compose up -d
mvn spring-boot:run -Dspring-boot.run.profiles=docker
```

Run production-style adapters against external systems:

```bash
docker compose up -d
AWS_REGION=us-east-1 \
RESOURCEOPS_BUCKET_PREFIX=resourceops-dev \
mvn spring-boot:run -Dspring-boot.run.profiles=docker,production
```

The default `resourceops.provisioning.mode=simulated` keeps local demos stable. The `production` profile switches to real adapters:

- Kafka topics are created/deleted with Kafka AdminClient.
- Database schemas are created/dropped with JDBC.
- Redis namespaces are registered/deleted with `StringRedisTemplate`.
- Storage buckets are created/deleted/tagged with AWS S3 SDK.

Useful local URLs:

- API: `http://localhost:8080`
- Swagger UI: `http://localhost:8080/swagger-ui.html`
- Actuator health: `http://localhost:8080/actuator/health`
- H2 console in default profile: `http://localhost:8080/h2-console`
- Kafka UI with Docker Compose: `http://localhost:8081`

## Demo Accounts

All seeded users use password `password123`.

| Email | Role | Team |
| --- | --- | --- |
| `developer@resourceops.dev` | `DEVELOPER` | Payment |
| `lead@resourceops.dev` | `TEAM_LEAD` | Payment |
| `analytics-dev@resourceops.dev` | `DEVELOPER` | Analytics |
| `analytics-lead@resourceops.dev` | `TEAM_LEAD` | Analytics |
| `platform@resourceops.dev` | `PLATFORM_ADMIN` | Platform |
| `auditor@resourceops.dev` | `AUDITOR` | Platform |
| `security@resourceops.dev` | `SECURITY_ADMIN` | Platform |

## Example API Flow

Login:

```bash
TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"developer@resourceops.dev","password":"password123"}' | jq -r .accessToken)
```

Create and submit a request:

```bash
curl -s -X POST http://localhost:8080/api/resource-requests \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{
    "resourceType": "KAFKA_TOPIC",
    "resourceName": "payment-events-dev",
    "environment": "DEV",
    "requestedAmount": 1,
    "expiresAt": "2026-08-01T00:00:00Z",
    "reason": "Needed for payment service integration testing",
    "saveAsDraft": false
  }'
```

Approve as the Payment team lead:

```bash
LEAD_TOKEN=$(curl -s -X POST http://localhost:8080/api/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"lead@resourceops.dev","password":"password123"}' | jq -r .accessToken)

curl -X POST http://localhost:8080/api/resource-requests/1/approve \
  -H "Authorization: Bearer $LEAD_TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"reason":"Approved for integration testing"}'
```

If Kafka is enabled, the outbox publisher will emit `resource.provision.requested` and the provisioning worker will create the resource asynchronously. If Kafka is disabled, the workflow and outbox records are still persisted for local inspection.

## Project Structure

```text
src/main/java/com/resourceops
  auth/            JWT login, security filter, principal, resource authorization
  resource/        request lifecycle, controllers, DTOs, state machine
  approval/        approval policy rules and ordered approval steps
  quota/           quota reservation and used/reserved accounting
  provisioning/    tasks, workers, provisioner strategy implementations
  outbox/          transactional outbox entity, service, publisher
  kafka/           event contracts, producer, listeners, DLQ replay APIs
  audit/           audit log persistence and query
  cleanup/         expiration cleanup scheduler
  bootstrap/       demo users, teams, quotas
  common/          enums, exceptions, config
```

## Testing

The test suite covers:

- Valid and invalid state machine transitions.
- End-to-end create -> approve -> provision workflow.
- Multi-step approval persistence.
- Idempotent handling of duplicate provisioning events.
- Provisioning failure, retry exhaustion, and quota release.
- JWT login and team-scoped approval authorization.
- Testcontainers PostgreSQL/Kafka smoke test, enabled with `RESOURCEOPS_RUN_TESTCONTAINERS=true`.

Run:

```bash
mvn test
```

Run PostgreSQL/Kafka Testcontainers tests on a machine with Docker:

```bash
RESOURCEOPS_RUN_TESTCONTAINERS=true mvn -Ptestcontainers -Dtest=ProductionInfrastructureIntegrationTest test
```

## Key Technical Highlights

- **Transactional Outbox:** request status, quota reservation, audit logs, provisioning task creation, and outbox event insertion are committed atomically.
- **Idempotent Kafka Consumers:** workers check `processed_events` before handling an event and use deterministic resource names plus unique constraints.
- **Real Provisioner Adapters:** production mode calls Kafka AdminClient, JDBC, RedisTemplate, and AWS S3 SDK.
- **DLQ + Replay:** exhausted failures are stored in `dlq_events`, published to DLQ topics, and can be replayed by platform admins.
- **Multi-Step Approval:** approval requirements are persisted as ordered `approval_steps`.
- **Quota Reservation:** approved or pending requests reserve quota before provisioning completes, preventing concurrent over-allocation.
- **State Machine:** lifecycle transitions are explicit and validated in code.
- **Security Depth:** role checks are combined with resource-level team ownership rules.
- **Observability:** correlation IDs, MDC logs, Micrometer counters, and Prometheus endpoint.
- **Extensible Provisioning:** new resource types can be added by implementing `ResourceProvisioner` and registering a Spring component.

## Documentation

- [Architecture](docs/architecture.md)
- [API Reference](docs/api.md)
- [Runbook](docs/runbook.md)

## Resume Positioning

ResourceOps should be described as an internal engineering governance platform, not a public cloud clone. The value is workflow control, quota safety, asynchronous provisioning, consistency, idempotency, auditability, and extensibility.
