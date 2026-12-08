# APIForge – API Management Platform

APIForge is a full-stack API management platform: a Java 21 / Spring Boot 4.2.0
REST backend with an Nginx-served React/Vite SPA frontend, backed by MySQL 8
and Redis 7 and orchestrated with Docker Compose. It registers and catalogs
APIs, manages subscriptions, plans, API keys, rate limits, usage analytics,
audit logging, and role-based access control. APIForge is an API management
catalog, not an API gateway or proxy — it does not execute or proxy calls to
upstream or remote APIs described by catalog entries.

## Table of Contents

- [Project Overview](#project-overview)
- [Key Features](#key-features)
- [Technology Stack](#technology-stack)
- [Architecture Summary](#architecture-summary)
- [Project Documentation](#project-documentation)
  - [Architecture](docs/architecture.md)
  - [Demo Guide](docs/demo-guide.md)
- [Screenshots](#screenshots)
- [Workflows](#workflows)
  - [Admin Workflow](#admin-workflow)
  - [Developer Workflow](#developer-workflow)
- [Start locally](#start-locally)
- [Docker Deployment](#docker-deployment)
- [Authentication and Authorization](#authentication-and-authorization)
- [REST Endpoints](#rest-endpoints)
- [API Key Usage Analytics](#api-key-usage-analytics)
- [API Key Rate Limits and Quota](#api-key-rate-limits-and-quota)
- [API Lifecycle Management](#api-lifecycle-management)
- [API Subscription Management](#api-subscription-management)
- [API Plan Management](#api-plan-management)
- [API Version Management](#api-version-management)
- [API Keys](#api-keys)
- [Example Payloads](#example-payloads)
- [OpenAPI](#openapi)
- [Database Tables](#database-tables)
- [Manual Verification Checklist](#manual-verification-checklist)
- [Known Limitations](#known-limitations)

## Project Overview

APIForge is an API management platform, not an API gateway or proxy. It
registers and catalogs APIs, manages developer subscriptions and API keys,
enforces rate limits and quotas for catalog access, and provides operational
audit logs and dashboards. It does not execute or proxy calls to upstream or
remote APIs described by catalog entries.

## Key Features

- **API registry**: Create, read, update, list, and delete APIs with lifecycle
  states (`DRAFT`, `PUBLISHED`, `DEPRECATED`, `RETIRED`).
- **Subscriptions**: Developers request subscriptions; administrators approve,
  reject, and assign plans.
- **Plans**: Admins create and manage `Free Starter` and `Basic` plans with
  daily request limits.
- **API keys**: Developers create read-only API keys for catalog access; keys
  are hashed in storage and shown raw only at creation.
- **Rate limiting and quota**: Per-key fixed-window rate limits and
  subscription daily quotas enforced through Redis with fail-closed behavior.
- **Access control**: Role-based access control (`ADMIN`, `DEVELOPER`) with
  JWT authentication and centralized error responses.
- **Observability**: Request logs, audit logs, usage analytics, dashboard
  totals, and Spring Boot Actuator health/metrics endpoints.
- **Containerized deployment**: Multi-service Docker Compose stack with
  non-root containers, read-only root filesystems, and no-new-privileges.

## Technology Stack

- **Backend**: Java 21, Spring Boot 4.2.0, Spring Data JPA, Hibernate, MySQL 8
- **Frontend**: React, Vite, Nginx
- **Caching / rate-limit counters**: Redis 7
- **Orchestration**: Docker, Docker Compose
- **API documentation**: OpenAPI 3, Swagger UI

## Architecture Summary

The backend uses a layered controller → service → repository → MySQL
architecture. API requests are authenticated with JWTs (or API keys for
read-only catalog access). Rate-limit counters and subscription quotas are
stored in Redis; MySQL is the source of truth for plans, policies, users,
roles, APIs, versions, subscriptions, keys, logs, and audit events. The
frontend is an Nginx-served SPA that calls the backend through same-origin
`/api` routes.

## Project Documentation

- [Architecture](docs/architecture.md)
- [Demo Guide](docs/demo-guide.md)

## Screenshots

Browse all seven Admin and Developer Portal captures in the
[screenshot gallery](docs/screenshots/README.md).

## Workflows

### Admin Workflow

1. Provision users and roles (`POST /api/users`, `POST /api/roles`).
2. Create and manage APIs (`POST /api/apis`, `PUT /api/apis/{apiId}`).
3. Advance API lifecycle states (`PATCH /api/apis/{apiId}/lifecycle`).
4. Create and manage plans (`POST /api/plans`, `PATCH /api/plans/{planId}/activation`).
5. Approve or reject subscriptions (`PATCH /api/subscriptions/{subscriptionId}/review`).
6. Assign plans to subscriptions (`PUT /api/subscriptions/{subscriptionId}/plan`).
7. Review request logs, audit logs, API-key usage, and dashboard metrics.

### Developer Workflow

1. Browse the API catalog (`GET /api/apis`, `GET /api/apis/{apiId}`).
2. Request subscriptions to APIs (`POST /api/apis/{apiId}/subscriptions`).
3. Create API keys for read-only catalog access (`POST /api/api-keys`).
4. Manage own subscriptions, keys, and key rate-limit policies (read-only).

## Start locally

Requirements: Java 21, Maven Wrapper, a reachable MySQL instance, and Redis 7.
MySQL is configured by the existing `spring.datasource.*` properties in
`src/main/resources/application.properties`.

Start Redis locally with Docker if it is not already running:

```powershell
docker run --name apiforge-redis -p 6379:6379 -d redis:7-alpine
docker exec apiforge-redis redis-cli ping
```

The ping command should return `PONG`. If the container already exists, start it
with `docker start apiforge-redis` instead of creating another container.
Spring Boot connects to `localhost:6379` by default. Override the host, port,
optional username/password, and connection/read timeouts with
`APIFORGE_REDIS_HOST`, `APIFORGE_REDIS_PORT`, `APIFORGE_REDIS_USERNAME`,
`APIFORGE_REDIS_PASSWORD`, `APIFORGE_REDIS_CONNECT_TIMEOUT`, and
`APIFORGE_REDIS_TIMEOUT`.

Set the database username and password in the current PowerShell session before
starting the application. Replace the placeholders locally; do not commit real
credentials:

```powershell
$env:APIFORGE_DB_USERNAME = "<your-MySQL-username>"
$env:APIFORGE_DB_PASSWORD = "<your-MySQL-password>"
```

Both variables are required. The application will fail during startup if either
is missing; there are no default database credentials.

Set a private JWT signing key (at least 32 UTF-8 bytes). A random value can be
generated locally with `openssl rand -base64 32`; do not commit it:

```powershell
$env:APIFORGE_JWT_SECRET = "<locally-generated-secret>"
$env:APIFORGE_JWT_EXPIRATION_MINUTES = "60"
```

If the database does not already contain an enabled `ADMIN`, provide the
bootstrap administrator credentials before startup. The password must be at
least 12 characters and no more than 72 UTF-8 bytes.

```powershell
$env:APIFORGE_BOOTSTRAP_ADMIN_NAME = "<administrator-name>"
$env:APIFORGE_BOOTSTRAP_ADMIN_EMAIL = "<administrator-email>"
$env:APIFORGE_BOOTSTRAP_ADMIN_PASSWORD = "<private-password>"
```

Start the application from the project directory:

```powershell
.\mvnw.cmd spring-boot:run
```

The existing MySQL connection settings, port `8080`, and Hibernate
`ddl-auto=update` setting are retained. Hibernate creates or updates the
application tables at startup; review this behavior and use managed migrations
before production deployment.

### Health monitoring

The existing public `GET /api/health` response is unchanged. Actuator exposes
health and the Prometheus scrape endpoint:

- `GET /actuator/health`: overall application status.
- `GET /actuator/health/liveness`: process liveness; it does not depend on
  MySQL or Redis health.
- `GET /actuator/health/readiness`: startup readiness plus MySQL and Redis
  health. It remains unavailable until application initialization is complete.

Unauthenticated health responses expose only the configured public health
status and probe group names, not component details. Component names and details
are shown only to an authenticated `ADMIN` JWT. When unhealthy, Admin-visible
health details may include error metadata supplied by health contributors; it
is not guaranteed to be sanitized. `GET /actuator/prometheus` requires an
`ADMIN` JWT. All other `/actuator` paths are denied and are not exposed.

The built-in Spring MVC instrumentation exports `http_server_requests_seconds`
with request counts (`_count`), total duration (`_sum`), and maximum duration
(`_max`). Its standard labels include HTTP method, status, outcome, exception
type, and the matched route template (not the raw URL). No custom metric labels
are added.

Configure Prometheus to scrape the endpoint using a securely provisioned,
current Admin JWT; do not put credentials in this repository:

```yaml
scrape_configs:
  - job_name: apiforge
    metrics_path: /actuator/prometheus
    bearer_token_file: /run/secrets/apiforge-admin-jwt
    static_configs:
      - targets: ["localhost:8080"]
```

Protect and refresh the token file according to your deployment's secret
management and JWT expiration policy.

### Application logs and request correlation

Console application logs use Spring Boot's Logstash-compatible structured JSON
format. The `correlationId` field is populated from `X-Correlation-ID` for the
duration of each request, and the same ID is returned in the response header.
Incoming IDs are accepted only when they contain 1-64 ASCII letters, digits,
periods, underscores, or hyphens; missing or invalid IDs are replaced with a
generated UUID.

Application logs do not record credentials, authorization headers, request or
response bodies, or database connection details. Existing database-backed API
request and audit logs remain separate and unchanged. Correlation IDs are not
added as metric labels; HTTP metrics retain bounded standard labels including
the matched route template.

Ship the JSON console output to the deployment's log collector and use
`correlationId` to find related application log entries. For operational
monitoring, Prometheus can scrape `GET /actuator/prometheus` with a current
Admin JWT as described above; use the public liveness and readiness endpoints
for process and dependency health checks.

## Authentication and authorization

`POST /api/auth/login` authenticates an account and returns a signed JWT. Send
it on protected requests as `Authorization: Bearer <accessToken>`. Access is
stateless; the account and its current roles are loaded for each authenticated
request, so disabled accounts and changed roles take effect immediately.
Developers may also use an API key in the `X-API-Key` header for read-only
`GET /api/apis` and `GET /api/apis/{apiId}` requests. The key owner must have
an `APPROVED` subscription for each API returned or read.

- `ADMIN`: user and role management, logs, dashboard, and API registry.
- `DEVELOPER`: request and manage own API subscriptions, and read the API catalog.
- Accounts are provisioned by an administrator; public registration is not
  enabled.
- The initial `ADMIN` and `DEVELOPER` roles are created at startup.
- Built-in roles cannot be deleted. Roles assigned to users cannot be renamed
  or deleted.
- User deletion deactivates the account rather than physically removing it.

Login requests are limited to 30 requests per client IP in a rolling 5-minute
window and 10 requests per client IP plus normalized account identifier in a
rolling 15-minute window. Successful and unsuccessful credential submissions
both consume a request. Exceeding either limit returns HTTP `429` with a
`Retry-After` header in seconds; this does not permanently lock the account.
The client IP comes from the servlet connection address, not forwarded headers.
The limiter uses bounded in-memory counters: counters reset on application
restart and are not shared between backend instances.

## REST endpoints

All endpoints are under `/api`. Except for health and login, endpoints require
authentication. API keys are accepted only for the two read-only API catalog
GET endpoints described below.

| Method | Path | Access | Purpose |
|---|---|---|---|
| GET | `/api/health` | Public | Health/readiness response (`503` while startup initialization is incomplete) |
| POST | `/api/auth/login` | Public | Issue a JWT |
| GET | `/api/apis?page=0&size=10&sort=createdAt,desc` | ADMIN, DEVELOPER, API key | Page and sort the API catalog |
| GET | `/api/apis/{apiId}` | ADMIN, DEVELOPER, API key | Read one API |
| POST | `/api/apis` | ADMIN | Create an API; returns `201` and `Location` |
| PUT | `/api/apis/{apiId}` | ADMIN | Replace API fields |
| PATCH | `/api/apis/{apiId}/lifecycle` | ADMIN (JWT) | Advance one API lifecycle state |
| DELETE | `/api/apis/{apiId}` | ADMIN | Delete an API; returns `204` |
| POST | `/api/apis/{apiId}/versions` | ADMIN (JWT) | Create an immutable API version |
| GET | `/api/apis/{apiId}/versions` | ADMIN, DEVELOPER (JWT) | Page through an API's versions |
| GET | `/api/apis/{apiId}/versions/{versionId}` | ADMIN, DEVELOPER (JWT) | Read one version belonging to the API |
| POST | `/api/apis/{apiId}/subscriptions` | DEVELOPER (JWT) | Request a subscription; returns `201` |
| GET | `/api/subscriptions?status=PENDING&page=0&size=20` | ADMIN, DEVELOPER (JWT) | Page through all subscriptions as Admin or own subscriptions as Developer |
| GET | `/api/subscriptions/{subscriptionId}` | ADMIN, DEVELOPER (JWT; own subscription only for Developer) | Read a subscription |
| DELETE | `/api/subscriptions/{subscriptionId}` | DEVELOPER (JWT; own PENDING subscription) | Cancel a pending subscription; returns `204` |
| PATCH | `/api/subscriptions/{subscriptionId}/review` | ADMIN (JWT) | Approve or reject a pending subscription |
| PUT | `/api/subscriptions/{subscriptionId}/plan` | ADMIN (JWT) | Assign an active plan to an approved subscription |
| POST | `/api/plans` | ADMIN (JWT) | Create an API plan; returns `201` |
| GET | `/api/plans` | ADMIN (JWT) | List API plans |
| GET | `/api/plans/{planId}` | ADMIN (JWT) | Read an API plan |
| PUT | `/api/plans/{planId}` | ADMIN (JWT) | Update plan details and daily request limit |
| PATCH | `/api/plans/{planId}/activation` | ADMIN (JWT) | Activate or deactivate a plan |
| POST | `/api/api-keys` | DEVELOPER (JWT) | Create a key for the authenticated developer; raw key shown once |
| GET | `/api/api-keys` | ADMIN, DEVELOPER (JWT) | List the authenticated user's key metadata |
| DELETE | `/api/api-keys/{apiKeyId}` | ADMIN, DEVELOPER (JWT) | Revoke the authenticated user's key |
| GET | `/api/api-keys/{apiKeyId}/usage` | ADMIN, DEVELOPER (JWT; own key only) | Page through usage for an owned key |
| GET | `/api/api-keys/{apiKeyId}/usage/summary` | ADMIN, DEVELOPER (JWT; own key only) | Summarize usage for an owned key |
| GET | `/api/api-keys/{apiKeyId}/quota` | DEVELOPER (JWT; own key only) | Read the current policy and quota |
| GET | `/api/users/{userId}/api-keys` | ADMIN (JWT) | List a user's key metadata |
| DELETE | `/api/users/{userId}/api-keys/{apiKeyId}` | ADMIN (JWT) | Revoke a user's key |
| GET | `/api/users/{userId}/api-keys/{apiKeyId}/usage` | ADMIN (JWT) | Page through usage for a user's key |
| GET | `/api/users/{userId}/api-keys/{apiKeyId}/usage/summary` | ADMIN (JWT) | Summarize usage for a user's key |
| GET | `/api/users/{userId}/api-keys/{apiKeyId}/rate-limit` | ADMIN (JWT) | Read a user's key policy and current quota |
| PUT | `/api/users/{userId}/api-keys/{apiKeyId}/rate-limit` | ADMIN (JWT) | Enable/disable or update a user's key policy |
| GET | `/api/users?page=0&size=10&sort=createdAt,desc` | ADMIN | Page and sort users |
| GET | `/api/users/{userId}` | ADMIN | Read one user |
| POST | `/api/users` | ADMIN | Provision a user; omitted role list defaults to DEVELOPER |
| PUT | `/api/users/{userId}` | ADMIN | Update user details, roles, enabled state, or password |
| DELETE | `/api/users/{userId}` | ADMIN | Deactivate a user; returns `204` |
| GET | `/api/roles` | ADMIN | List roles |
| POST | `/api/roles` | ADMIN | Create a role |
| PUT | `/api/roles/{roleId}` | ADMIN | Rename an unassigned, non-built-in role |
| DELETE | `/api/roles/{roleId}` | ADMIN | Delete an unassigned, non-built-in role |
| GET | `/api/logs/requests?page=0&size=20` | ADMIN | Page through request metadata |
| GET | `/api/logs/audit?page=0&size=20` | ADMIN | Page through management audit events |
| GET | `/api/dashboard` | ADMIN | Read API, user, and last-24-hour request totals |

Page sizes are limited to 1–100. Request logs contain method, URI path, status,
duration, client IP, and authenticated username; request bodies and query
strings are not recorded. Audit events record the actor, action, entity type,
and entity ID.

### API key usage analytics

Only requests authenticated with a valid API key are recorded as API-key
usage. This includes requests whose final response is 4xx or 5xx; failed key
authentication and JWT-only requests are not included. As API keys remain
restricted to the read-only API catalog routes, usage records describe those
APIForge catalog requests, not calls to external APIs.

Developers can retrieve history and summary data for their own keys. Admins can
retrieve the same data under a specific user's key. History accepts `page`
(default `0`), `size` (default `20`, maximum `100`), and `sort` (default
`createdAt,desc`). Supported sort fields are `usageId`, `httpMethod`, `path`,
`statusCode`, `durationMs`, and `createdAt`; directions are `asc` or `desc`.
Optional `from` and `to` values must both be ISO-8601 instants, with `from`
before `to`, `to` no later than the current time, and a range no greater than
90 days. History without a range returns all available records.

Summary endpoints accept the same optional date range; when omitted, they
summarize the last 30 days. The `from` bound is inclusive and `to` is
exclusive. Summaries report total requests, responses below 400, 4xx responses,
5xx responses, and average duration in milliseconds. Usage records store the
API key ID, method, URI path, status, duration, and timestamp. They do not
store key secrets, headers, request bodies, query strings, or client IPs.

### API key rate limits and quota

Each API key has a persistent rate-limit policy. New keys default to **60
requests per 60 seconds**. Existing keys are backfilled at application startup.
An unavailable policy or Redis rate-limit storage failure does not allow the
API request through; the request receives HTTP `503` until enforcement is
available.
Pooled MySQL connections use a three-second InnoDB lock-wait timeout, which
also bounds other InnoDB lock waits on those connections. A timeout while
consuming quota or updating a policy returns HTTP `503` using the standard API
error body; unrelated database errors retain their existing handling.

API-key-authenticated requests to `GET /api/apis` and
`GET /api/apis/{apiId}` use the key's fixed UTC window. The window starts at
the UTC epoch-aligned boundary for its configured length. For example, a
60-second policy resets at each UTC minute boundary. Admitted requests
increment the counter; rejected requests do not. A policy update resets that
key's counter in the current UTC-aligned window; normal resets continue at the
configured window boundaries.

Direct API-key reads of `GET /api/apis/{apiId}` also enforce the assigned
plan's daily request limit for the owner's APPROVED Developer/API
subscription. This is a shared counter: all API keys owned by the same
Developer consume the same daily quota for that subscription. The quota resets
at UTC midnight, using Redis server time. The collection endpoint
`GET /api/apis` remains subject only to the per-key fixed-window policy because
one collection response can contain APIs from multiple subscriptions. JWT-only
requests are not subject to either API-key limit. These limits meter APIForge
catalog access, not upstream API execution.

An Admin can read or update a policy using the user-scoped endpoints above.
The `PUT` request requires all fields and validates `requestLimit` from 1 to
10,000, `windowSeconds` from 1 to 3,600, and `enabled` as a boolean:

```json
{
  "enabled": true,
  "requestLimit": 120,
  "windowSeconds": 60
}
```

Developers can read the per-key quota only for their own keys with
`GET /api/api-keys/{apiKeyId}/quota`. Developers cannot modify policies, and
an ownership mismatch returns `404` without revealing another user's policy.
An explicitly disabled per-key policy bypasses only the short-window limit.
On a direct detail read with an approved subscription, the daily subscription
quota remains enforced and its headers are still returned. On collection reads,
a disabled per-key policy admits valid API-key requests without rate-limit
headers. Disabling is Admin-only and audited. A missing policy is not treated
as disabled.

Responses with an enabled per-key policy include `RateLimit-Limit`,
`RateLimit-Remaining`, and `RateLimit-Reset`. For direct detail reads with an
approved subscription, responses also include
`Subscription-RateLimit-Limit`, `Subscription-RateLimit-Remaining`, and
`Subscription-RateLimit-Reset`. Reset values are seconds until the respective
fixed-window or UTC-midnight reset, rounded up. If either quota is exceeded,
the API returns `429 Too Many Requests`, the standard API error body, and
`Retry-After` in seconds. If both are exceeded, `Retry-After` uses the later
reset time because both limits must permit the next request. Rate-limited
calls remain visible in API-key usage history with status 429; JWT-only calls
do not consume API-key quota.
The `updatedAt` field in policy and quota responses records the most recent
policy modification; Redis counter activity does not update it.

MySQL remains the source of truth for the per-key policy and assigned plan.
Redis stores counters under versioned, non-secret key namespaces; raw API key
credentials are never sent to Redis or included in rate-limit logs. One Redis
Lua operation checks both the per-key fixed-window counter and the
subscription's daily counter before changing either. It increments both only
when both limits allow the request. Concurrent backend instances connected to
the same Redis primary share the counters atomically. Per-key counter keys
include the per-key policy version; plan policy versions do not form part of
the daily counter key.

Updating a plan's daily limit or changing an assigned plan does not reset
current-day usage. A lower limit blocks requests when usage is already at or
above it; a higher limit preserves usage and allows requests up to the new
limit. A request that loaded an older database quota snapshot before an update
may use that snapshot once. Deactivating an assigned plan does not invalidate
existing subscriptions; it only prevents new assignments.

If Redis is unavailable or returns invalid counter state, or an approved
subscription has no valid assigned plan, enforcement fails closed with HTTP
`503`; there is no fallback to local or MySQL counters. A 503 response does not
include quota snapshot headers. Collection requests and direct reads without an
approved subscription do not receive subscription quota headers. Fixed
windows can allow a burst around a window boundary. These limits apply only to
APIForge's catalog endpoints; APIForge does not execute or proxy upstream API
requests.

The API catalog accepts `page` (default `0`), `size` (default `10`), and
`sort` (default `createdAt,desc`), plus optional `search`, `httpMethod`, and
`status` filters. `search` performs a case-insensitive partial match against
the API name or description. `httpMethod` matches a supported HTTP method
(`GET`, `POST`, `PUT`, `PATCH`, `DELETE`, `OPTIONS`, or `HEAD`), and `status`
currently accepts the defined API status `ACTIVE`. Method and status matching
is case-insensitive. Unsupported status values return HTTP `400`. Filters can
be combined and are applied before pagination;
omitting a filter leaves that field unrestricted. Sort values use
`field,asc` or `field,desc`; sortable fields are `id` (alias for `apiId`),
`apiId`, `name`, `description`, `baseUrl`, `endpoint`, `httpMethod`, `status`,
`createdAt`, and `updatedAt`. When sorting by another field, `apiId` ascending
is added as a stable tie-breaker. For example:

```text
/api/apis?search=inventory&page=0&size=10&sort=name,asc
/api/apis?httpMethod=GET&status=ACTIVE&page=0&size=20
/api/apis?search=internal&httpMethod=POST&status=ACTIVE
```

The response contains
`content` with the existing API response objects, plus `totalElements`,
`totalPages`, `size`, `number`, `first`, `last`, and `empty`.

### API lifecycle management

Every API has a separate `lifecycleStatus`, initially `DRAFT`. This is distinct
from the existing catalog `status` field (currently `ACTIVE`). The only allowed
transitions are `DRAFT` → `PUBLISHED` → `DEPRECATED` → `RETIRED`, one step per
request. Skipping a state, moving backward, repeating the current state, and
changing a `RETIRED` API are rejected with HTTP `409`. Invalid or missing
status values return HTTP `400`.

Only an authenticated ADMIN using a JWT can advance the lifecycle. API keys and
DEVELOPER accounts cannot use this endpoint. Create and ordinary update
requests do not accept lifecycle changes; use:

```http
PATCH /api/apis/{apiId}/lifecycle
Authorization: Bearer <adminAccessToken>
Content-Type: application/json

{
  "status": "PUBLISHED"
}
```

The `200` response is the updated API object and includes its `lifecycleStatus`.
Each successful transition is recorded in the existing audit log as an `API`
event with action `LIFECYCLE_<previous>_TO_<new>`, the API ID, authenticated
Admin actor, and timestamp. Invalid transitions are not audited.

### API subscription management

Developers with a JWT can request a subscription with
`POST /api/apis/{apiId}/subscriptions`. The developer is derived from the
authenticated account; no developer ID is accepted from the request. New
subscriptions start as `PENDING`. Missing APIs return `404`; retired APIs and
duplicate developer/API subscriptions return `409`. A unique database
constraint permits at most one subscription record for each developer/API pair,
including after rejection or cancellation.

Developers can list and view only their own records. Admins can list and view
all records. Lists accept an optional `status` and use `page`/`size` pagination
(page is non-negative; size is 1–100), ordered newest first. Developers can
cancel only their own `PENDING` subscriptions. Admins can approve or reject
only `PENDING` subscriptions at
`PATCH /api/subscriptions/{subscriptionId}/review`, using a JSON body such as:

```json
{
  "status": "REJECTED",
  "rejectionReason": "Please provide a more specific use case."
}
```

`status` must be `APPROVED` or `REJECTED`; a rejection reason is required when
rejecting and may contain at most 500 characters. A subscription cannot be
reviewed or cancelled after it leaves `PENDING`. Successful requests,
cancellations, approvals, and rejections are recorded in the audit log.

Approving a pending subscription assigns the currently active Free Starter plan in
the same transaction as the approval. If there is no active Free Starter plan, the
approval returns `409` and the subscription remains pending. Existing approved
subscriptions without a plan are backfilled to the active Free Starter plan during
startup in locked batches; each assignment is audited as `SYSTEM`. Startup
fails if eligible subscriptions exist but no active Free Starter plan is available.
The public health endpoint returns `503` until startup runners, including this
backfill, have completed, so readiness checks should prevent traffic from being
routed to an instance before it reports `200`.

Admins can assign or change a plan on an approved subscription with
`PUT /api/subscriptions/{subscriptionId}/plan`:

```json
{
  "planId": 2
}
```

`planId` is required and positive. Unknown subscriptions or plans return
`404`; non-approved subscriptions and inactive target plans return `409`.
Repeating an assignment to the same active plan is idempotent and does not
create a duplicate audit event. Plan assignment changes and automatic/backfill
assignments are audited with the old and new plan IDs. Developers can see the
safe plan summary on their own subscription responses but cannot assign plans.
Deactivating a plan does not remove it from subscriptions already assigned to
it; inactive plans cannot be newly assigned.
Subscription history prevents deletion of its API. Retired APIs cannot receive
new subscriptions; this does not automatically revoke existing approved
subscriptions.

API-key entitlement enforcement applies only to APIForge catalog access: API
keys see only APIs with an `APPROVED` subscription for their owner, and direct
catalog reads require approval for that API. It does not authorize or execute
requests against upstream APIs. APIForge is not an API gateway or proxy.

### API plan management

All plan endpoints require an Admin JWT. The currently used plan codes are
`FREE` (Free Starter) and `BASIC` (Basic); each code can be created once. Plans
are not seeded automatically, and their daily request limits must be supplied
by an Admin. A newly created plan is active by default.

Create a plan with `POST /api/plans`:

```json
{
  "code": "BASIC",
  "name": "Basic",
  "description": "Basic API plan",
  "dailyRequestLimit": 1000
}
```

The code is required and supported; the name is required and limited to 100
characters; description is optional and limited to 500 characters; and
`dailyRequestLimit` must be a positive integer. Duplicate codes return `409`.
The code cannot be changed through `PUT /api/plans/{planId}`; updates require
name, description, and daily request limit. The internal policy version is not
accepted from clients and increments only when the daily limit changes.

Activate or deactivate a plan using `PATCH /api/plans/{planId}/activation` with
`{"active": true}` or `{"active": false}`. Plan creation, updates, and actual
activation-state changes are written to the audit log. Plans cannot be deleted.

Assigned plan daily quotas are enforced for API-key direct catalog detail
reads, in addition to the per-key fixed-window policy. Collection reads remain
per-key-only. Plan assignment controls catalog subscription metadata and
catalog-access quotas; APIForge does not execute or proxy upstream API
requests.

### API version management

Versions are immutable snapshots belonging to one API. An Admin can create a
version; Admins and Developers using JWTs can read version records. API-key
authentication is not accepted on version endpoints. Version creation copies
any omitted snapshot values (`name`, `description`, `baseUrl`, `endpoint`, and
`httpMethod`) from the parent API without changing the parent API or its
lifecycle state. `releaseNotes` is optional.

Create a version with `POST /api/apis/{apiId}/versions`:

```json
{
  "version": "1.2.0",
  "releaseNotes": "Adds item search",
  "endpoint": "/v2/items"
}
```

The endpoint returns `201` with the created snapshot and a `Location` header.
Version labels must be unique within the parent API; duplicates return `409`.
Creating a version for a `RETIRED` API also returns `409`. Versions can be
listed with `GET /api/apis/{apiId}/versions?page=0&size=10`; results are ordered
newest first. `GET /api/apis/{apiId}/versions/{versionId}` returns a version
only when it belongs to that API. Missing APIs or versions, including a version
requested under the wrong API, return `404`.

There are no version update or delete endpoints. An API with version history
cannot be deleted; `DELETE /api/apis/{apiId}` returns `409` to preserve its
versions. Successful creation is audited as `CREATE_VERSION` / `API_VERSION`;
the audit entity ID is `apiId:versionId:version`, along with the authenticated
actor and timestamp.

The user list accepts `page` (default `0`), `size` (default `10`), and `sort`
(default `createdAt,desc`). Sort values use `field,asc` or `field,desc`;
sortable fields are `id` (alias for `userId`), `userId`, `fullName`, `email`,
`enabled`, `createdAt`, and `updatedAt`. When sorting by another field,
`userId` ascending is added as a stable tie-breaker. The paginated response
uses the existing user response fields and does not include credentials.

### API keys

Create a key as a Developer using a JWT. The `name` field is required and
must be no more than 100 characters. The requested expiration is required and
must be in the future, no more than 90 days away:

```http
POST /api/api-keys
Authorization: Bearer <accessToken>
Content-Type: application/json

{
  "name": "CI integration",
  "expiresAt": "2027-01-15T12:00:00Z"
}
```

The `201` response contains the complete key once, in its `apiKey` field.
Copy it securely at creation time; subsequent list responses contain only
metadata (`apiKeyId`, `keyId`, name, creation/expiry and revocation times).
The database stores only the SHA-256 digest of the random secret, not the
complete key. Expired and revoked keys cannot authenticate. Developers can
list or revoke only their own keys; ADMIN can list and revoke keys for any
user through the `/api/users/{userId}/api-keys` endpoints. These management
endpoints require a JWT; API keys cannot manage keys. Keys are rejected when
their owner is disabled or no longer has the DEVELOPER role. Send keys only
over HTTPS and never place them in a URL.

Use the created value only for the read-only API catalog routes:

```http
GET /api/apis?page=0&size=10
X-API-Key: <apiKey-from-create-response>
```

API-key authentication is limited to `GET /api/apis` and
`GET /api/apis/{apiId}` and always receives DEVELOPER-level access. It cannot
access Admin endpoints or mutate the catalog. Requests containing both a
Bearer credential and `X-API-Key` are rejected. The request logger records
request metadata, not headers or bodies. This feature authenticates requests
to APIForge's catalog; it is not an API gateway or a proxy for the remote APIs
described by catalog entries.

### Example payloads

Login:

```json
{
  "email": "admin@example.com",
  "password": "<private-password>"
}
```

Create an API:

```json
{
  "name": "Example API",
  "description": "Internal service",
  "baseUrl": "https://api.example.com",
  "endpoint": "/v1/items",
  "httpMethod": "GET",
  "status": "ACTIVE"
}
```

Create a user (omit `roleNames` to assign `DEVELOPER`):

```json
{
  "fullName": "Developer",
  "email": "developer@example.com",
  "password": "<private-password>",
  "roleNames": ["DEVELOPER"]
}
```

Validation errors return HTTP `400` with a timestamp, status, message, and
field-specific errors. Missing records return `404`; duplicate or conflicting
operations return `409`; invalid login returns `401`.
API base URLs must not contain embedded user credentials.

Protected endpoints return `401` when authentication is missing or invalid,
and `403` when an authenticated account lacks the required role. Swagger UI
requires you to authorize with the access token returned by the login call.

## OpenAPI

- Swagger UI: `http://localhost:8080/swagger-ui.html`
- OpenAPI JSON: `http://localhost:8080/v3/api-docs`

Subscription-management endpoints require bearer authentication. API catalog
reads document bearer or API-key authentication; API keys are limited to
catalog entries for which their owner has an approved subscription. Health and
login do not require a token.

## Database tables

The existing `apis` table is retained. Hibernate schema updates add:

- `lifecycle_status` to `apis`, non-null with database default `DRAFT`; existing
  rows are initialized to `DRAFT` when Hibernate adds the column.
- `api_versions`: immutable version snapshots, a required API foreign key, and
  unique `(api_id, version)` labels.
- `api_subscriptions`: developer/API subscription requests and review state,
  foreign keys to developer, API, optional reviewer, and optional plan, unique
  `(developer_id, api_id)`, and indexes for developer/date, status/date, and
  status/plan backfill lookup.
- `api_plans`: unique supported plan code, plan details, daily request limit,
  active state, policy version, and timestamps.
- `app_users`: account name, unique email, BCrypt password hash, enabled state,
  and timestamps.
- `roles`: unique role names.
- `app_user_roles`: many-to-many user/role assignments.
- `api_request_logs`: request metadata and query-supporting indexes.
- `api_key_usage`: API-key request metadata and key/time index.
- `audit_logs`: management actions and timestamps.

There are no migration scripts in this starter. Back up the database and review
the generated schema changes before using existing or production data.

## Manual verification checklist

Compile-only validation does not replace runtime verification. Manually verify
with your mentor:

1. Startup with MySQL available, a strong JWT secret, and bootstrap admin values;
   then restart with an existing enabled admin and without bootstrap values.
2. Login success/failure, token expiration, malformed/tampered tokens, and
   requests with no token.
3. Authorization boundaries for ADMIN versus DEVELOPER across APIs, users,
   roles, logs, dashboard, health, and Swagger.
4. API create/read/list/update/delete, validation limits, invalid identifiers,
   and HTTP status/`Location` headers.
5. User create/update/deactivate, BCrypt-only password persistence, duplicate
   email handling, role assignment, and protection against removing the final
   enabled ADMIN.
6. Role create/update/delete, including assigned-role and built-in-role
   restrictions.
7. Request and audit log fields, pagination bounds, and that request bodies and
   query strings are absent from stored logs.
8. API-key usage recording for successful authentication with 2xx, 4xx, and
   5xx responses; verify invalid keys and JWT-only requests are not recorded.
9. Developer key ownership, admin user/key ownership, pagination, sorting,
   summary date bounds, and absence of secrets, query strings, bodies, and IPs
   in usage records.
10. Dashboard counts against known API, user, and request-log rows.
11. Hibernate schema updates on a disposable database before using an existing
   database.

## Known limitations

- JWT refresh/revocation endpoints, login rate limiting, and password reset
  flows are not implemented.
- Custom roles can be created and assigned, but only ADMIN and DEVELOPER have
  explicit application permissions.
- API registry records describe endpoints; this backend does not proxy or
  execute calls to the registered remote APIs.
- Request, API-key usage, and audit logs have no retention or export policy yet.
- Existing `ddl-auto=update` is convenient for development but is not a
  production migration strategy.
- Automated test coverage is not implemented, but manual API, frontend, Docker
  health, security configuration, and graceful-shutdown verification have been
  performed.

## Docker Deployment

### Prerequisites

- Docker Engine and Docker Compose (Compose file format used by the installed
  Compose plugin).
- No paid services are required; all images are public (Eclipse Temurin,
  Node, Nginx, MySQL, Redis).
- At least ~2 GB of memory available to Docker for the backend, MySQL, and
  Redis containers.

The existing local-development instructions remain unchanged: the backend
defaults to MySQL on `localhost:3306` and Redis on `localhost:6379`, and the
frontend `.env` keeps `VITE_API_BASE_URL=http://localhost:8080` for local
development with the Vite dev server.

### Configuration

1. Copy the environment template:

   ```powershell
   copy .env.example .env
   ```

2. Replace every placeholder value in `.env` with real secrets:
   - `MYSQL_ROOT_PASSWORD`, `MYSQL_USER`, `MYSQL_PASSWORD` for MySQL.
   - `APIFORGE_DB_USERNAME` / `APIFORGE_DB_PASSWORD` must match `MYSQL_USER`
     / `MYSQL_PASSWORD`.
   - `APIFORGE_JWT_SECRET`: a JWT signing secret of at least 32 characters
     (generate locally with `openssl rand -base64 32`).
   - Optionally provide `APIFORGE_BOOTSTRAP_ADMIN_*` to create the initial
     administrator when no enabled ADMIN exists.

`.env` contains secrets and is gitignored; never commit it. `.env.example`
contains only placeholders and is safe to commit.

### Startup

From the project directory:

```powershell
docker compose up -d --build
```

This builds the backend and frontend images, then starts MySQL, Redis, the
backend, and the frontend in dependency order (each service waits for its
dependencies to report healthy).

### Shutdown

```powershell
docker compose down
```

Stops and removes the containers while keeping the MySQL data volume (`apiforge_mysql_data`).

> **Warning:** `docker compose down -v` permanently deletes the MySQL named
> volume and all its database data.
> Back up the volume before destructive operations; see the backup procedure under
> [Persistent data](#persistent-data). This command is not part of routine shutdown;
> use it only when you intend to discard all persisted data.

To delete the persisted MySQL data as well:

```powershell
docker compose down -v
```

### Logs

```powershell
docker compose logs -f
docker compose logs -f backend frontend
```

### Health verification

```powershell
docker compose ps
```

All services should show `healthy`. Endpoints available on the host
(loopback only):

- Frontend (Nginx + SPA): `http://localhost/`
- API through the Nginx reverse proxy: `http://localhost/api/health`
- Backend liveness: `http://localhost:8080/actuator/health/liveness`
- Backend readiness: `http://localhost:8080/actuator/health/readiness`
- Swagger UI: `http://localhost:8080/swagger-ui.html`

Browser API requests go through Nginx on the same origin; Nginx reverse-
proxies `/api` to the backend container using its Compose service name, so no
public backend URL is required or hardcoded.

### Persistent data

- MySQL data is persisted in the named Docker volume `apiforge_mysql_data`
  and survives `docker compose down`. The command `docker compose down -v`
  **permanently deletes** this volume and all its database data.
  Always back up the volume before using `docker compose down -v`.
- Back up the volume before upgrades or destructive operations, for example:

  ```powershell
  docker compose down
  docker compose run --rm --no-deps -v "${PWD}:/backup" --entrypoint tar mysql -czf /backup/mysql-backup.tar.gz -C /var/lib/mysql .
  ```

  Stopping the stack first ensures the file-level backup is consistent. Using
  the Compose `mysql` service mounts the correct project-scoped volume.

- Run automated logical backups with `.\scripts\backup-database.ps1`. The script runs
  `mysqldump` against the healthy Compose MySQL service using the container's own
  `MYSQL_ROOT_PASSWORD` and `MYSQL_DATABASE` environment variables (`.env` secrets are
  never read or printed), verifies the dump, and saves it as
  `database-backups/apiforge_db_yyyyMMdd_HHmmss.sql`. The latest 7 timestamped
  backups are retained; `database-backups/apiforge_db_backup.sql` is never deleted.
- Logical vs physical backups: the volume tarball above is a physical file-level backup
  of the MySQL data volume and requires stopping the stack for consistency, while
  `.\scripts\backup-database.ps1` takes a logical SQL dump with `mysqldump` while MySQL
  is running. Logical dumps are typically portable across compatible MySQL versions and
  suited to restoring `apiforge_db`, but they do not cover MySQL system tables or binary logs.
- Safe restore warning: restoring overwrites all data in `apiforge_db` and cannot be
  undone. Stop the stack, back up the current data volume first, and test against a
  copy of the backup file rather than the original.

- Redis is ephemeral by design (rate-limit counters and similar state are
  cache-like; the application fails closed if Redis is unavailable).

### Ports and networking

| Service | Published port | Networks |
|---------|----------------|----------|
| frontend | 127.0.0.1:80 | frontend_net |
| backend | 127.0.0.1:8080 | frontend_net, backend_data_net |
| MySQL | not published | backend_data_net (internal) |
| Redis | not published | backend_data_net (internal) |

- `frontend_net`: connects the frontend and backend (for serving the SPA and
  API reverse proxy).
- `backend_data_net` (internal): connects the backend, MySQL, and Redis;
  **frontend cannot directly access MySQL or Redis**.
- MySQL and Redis are **not published** to host ports.
- Backend and frontend are bound to `127.0.0.1:8080` and `127.0.0.1:80` respectively (loopback only).

### Docker security

- **Backend**: runs as non-root `appuser` (UID/GID 999), uses a read-only root
  filesystem, drops all Linux capabilities (`cap_drop: ALL`), and has
  `no-new-privileges:true`.
- **Frontend**: runs non-root as the `nginx` user (UID/GID 101), uses a
  read-only root filesystem, drops all Linux capabilities (`cap_drop: ALL`),
  and has `no-new-privileges:true`. No capabilities are added (`cap_add`).
- **MySQL**: uses `no-new-privileges:true` (no explicit capability dropping).
- **Redis**: uses `no-new-privileges:true`.
- **Tmpfs**: backend mounts `/tmp` as tmpfs; frontend mounts
  `/var/cache/nginx`, `/var/run`, and `/tmp` as tmpfs.
- **Graceful shutdown**: the backend application respects a 20-second timeout
  per shutdown phase (`spring.lifecycle.timeout-per-shutdown-phase=20s`), and
  Docker Compose waits up to 30 seconds (`stop_grace_period: 30s`) before
  forcefully stopping the container.

### Notes

- The backend connects to Compose service names via
  `APIFORGE_DB_URL=jdbc:mysql://mysql:3306/apiforge_db` and
  `APIFORGE_REDIS_HOST=redis`, so no localhost dependency exists in the
  stack.
- The frontend production bundle is built with `VITE_API_BASE_URL=/api`;
  browser requests hit Nginx on the same origin and are proxied to the
  backend, which avoids CORS and hardcoded public backend URLs.
- The backend runs as a non-root user (`appuser`); the container image layers
  separate the build stage from the minimal JRE runtime stage.
