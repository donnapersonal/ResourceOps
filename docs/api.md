# API Reference

Base URL: `http://localhost:8080`

All endpoints except login require:

```http
Authorization: Bearer <jwt>
```

## Authentication

### POST `/api/auth/login`

Request:

```json
{
  "email": "developer@resourceops.dev",
  "password": "password123"
}
```

Response:

```json
{
  "accessToken": "eyJ...",
  "tokenType": "Bearer",
  "expiresAt": "2026-06-29T06:00:00Z",
  "user": {
    "id": 1,
    "email": "developer@resourceops.dev",
    "displayName": "Payment Developer",
    "role": "DEVELOPER",
    "teamId": 1,
    "teamName": "Payment"
  }
}
```

## Resource Requests

### POST `/api/resource-requests`

Creates a resource request. If `saveAsDraft=false`, the request is submitted immediately, quota is reserved, audit logs are written, and an outbox event is created.

Request:

```json
{
  "resourceType": "KAFKA_TOPIC",
  "resourceName": "payment-events-dev",
  "environment": "DEV",
  "requestedAmount": 1,
  "expiresAt": "2026-08-01T00:00:00Z",
  "reason": "Needed for payment service integration testing",
  "saveAsDraft": false
}
```

Response status: `201 Created`

Important response fields:

```json
{
  "id": 1,
  "resourceType": "KAFKA_TOPIC",
  "resourceName": "payment-events-dev",
  "status": "PENDING_APPROVAL",
  "requestedAmount": 1
}
```

### GET `/api/resource-requests/{requestId}`

Returns a request if the caller can view it.

### GET `/api/resource-requests/my`

Returns the authenticated user's requests.

### GET `/api/teams/{teamId}/resource-requests`

Returns team requests. Developers and team leads can view only their own team; auditors and platform/security admins can view all.

### POST `/api/resource-requests/{requestId}/submit`

Submits a draft request.

### POST `/api/resource-requests/{requestId}/approve`

Approves a pending request if the caller is an allowed approver.

Request:

```json
{
  "reason": "Approved for integration testing"
}
```

Approval policy:

- Normal dev resources: team lead approval.
- Production-like resources: platform admin approval.
- Large storage or DB requests: platform admin approval.
- Sensitive reason keywords such as `pii`, `pci`, `hipaa`, `customer data`, `sensitive`: security admin approval.

Approval requirements are persisted as ordered approval steps. A normal request creates one `TEAM_LEAD` step. Production-like, high-capacity, or sensitive requests create additional `PLATFORM_ADMIN` and/or `SECURITY_ADMIN` steps.

### GET `/api/resource-requests/{requestId}/approval-steps`

Returns the ordered approval chain:

```json
[
  {
    "id": 1,
    "requestId": 10,
    "approverRole": "TEAM_LEAD",
    "status": "APPROVED",
    "sequenceOrder": 1,
    "assignedTeamId": 1,
    "approverId": 2,
    "approverEmail": "lead@resourceops.dev",
    "decisionReason": "Approved",
    "createdAt": "2026-06-29T04:00:00Z",
    "decidedAt": "2026-06-29T04:05:00Z"
  }
]
```

### POST `/api/resource-requests/{requestId}/reject`

Rejects a pending request and releases reserved quota.

### POST `/api/resource-requests/{requestId}/cancel`

Cancels a draft/submitted/pending request by the requester and releases reserved quota.

## Provisioning Tasks

### GET `/api/provisioning-tasks/{taskId}`

Returns task status, retry count, max retry, idempotency key, and last error.

### POST `/api/provisioning-tasks/{taskId}/retry`

Platform-admin-only endpoint. Reserves quota again and re-enqueues a failed provisioning task.

## Resource Instances

### GET `/api/resources/{resourceId}`

Returns provisioned resource metadata.

### POST `/api/resources/{resourceId}/deprovision`

Requests asynchronous deprovisioning.

Request:

```json
{
  "reason": "Temporary integration environment no longer needed"
}
```

## Quotas

### GET `/api/teams/{teamId}/quotas`

Returns quota per resource type:

```json
[
  {
    "id": 1,
    "teamId": 1,
    "resourceType": "KAFKA_TOPIC",
    "limitValue": 20,
    "usedValue": 3,
    "reservedValue": 1,
    "availableValue": 16,
    "version": 4
  }
]
```

### PUT `/api/teams/{teamId}/quotas/{resourceType}`

Platform-admin-only endpoint.

Request:

```json
{
  "limitValue": 50
}
```

## Audit Logs

### GET `/api/audit-logs/resource-requests/{requestId}`

Returns audit logs for a request:

```json
[
  {
    "id": 1,
    "actorId": 1,
    "actorEmail": "developer@resourceops.dev",
    "action": "REQUEST_CREATED",
    "targetType": "RESOURCE_REQUEST",
    "targetId": 1,
    "oldStatus": null,
    "newStatus": "SUBMITTED",
    "reason": "Needed for payment service integration testing",
    "createdAt": "2026-06-29T04:00:00Z"
  }
]
```

## Error Format

```json
{
  "timestamp": "2026-06-29T04:00:00Z",
  "code": "QUOTA_EXCEEDED",
  "message": "Quota exceeded: available=0, requested=1",
  "details": []
}
```

Common status codes:

- `400`: validation or malformed request.
- `401`: invalid credentials or missing token.
- `403`: role/resource authorization denied.
- `404`: entity not found.
- `409`: quota conflict or invalid state transition.

## DLQ Events

### GET `/api/dlq-events`

Platform-admin-only endpoint. Returns open DLQ events.

### POST `/api/dlq-events/{id}/replay`

Replays the original payload to the original topic by creating a new outbox event.

### POST `/api/dlq-events/{id}/resolve`

Marks a DLQ event as resolved after manual investigation.
