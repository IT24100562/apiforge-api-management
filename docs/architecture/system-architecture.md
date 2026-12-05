# APIForge System Architecture

## 1. Overview and goals

APIForge is a Spring-based API management backend and catalog. It stores API
metadata and versions, manages developer subscriptions and plans, issues
credentials, enforces catalog-read quotas, and provides administrative
management and usage records.

The design separates HTTP endpoints, business rules, persistence, authentication,
and shared rate-limit state. MySQL is the source of truth for application data
and policy changes; Redis provides shared, atomic counters and active policy
snapshots used by request admission.

**APIForge is not currently a full upstream reverse-proxy API Gateway.** API
records describe `baseUrl`, endpoint, and method metadata, but the backend does
not forward catalog requests to those upstream URLs or proxy upstream API
traffic. API-key quotas therefore meter access to APIForge catalog reads, not
execution of an upstream API.

## 2. Technology stack

| Area | Implementation |
| --- | --- |
| Runtime | Java 21 |
| Application framework | Spring Boot 4.2, Spring MVC, Spring Security |
| Persistence | Spring Data JPA / Hibernate and MySQL |
| Shared counters and policy cache | Spring Data Redis and Redis Lua scripts |
| Authentication | JJWT-based signed bearer tokens; hashed API-key secrets |
| Validation and API description | Jakarta Bean Validation and springdoc OpenAPI |
| Operations | Spring Boot Actuator, Micrometer Prometheus registry, SLF4J |

Database credentials and the JWT signing secret are supplied through
environment-backed properties. Redis connection settings are configurable
through environment variables. JPA schema management is currently configured
with Hibernate `ddl-auto=update`.

## 3. High-level architecture

```mermaid
flowchart LR
    Client[HTTP client]
    Filters[Servlet filters<br/>correlation, authentication,<br/>rate limiting, request logging]
    Controllers[REST controllers]
    Services[Application services<br/>business rules and transactions]
    Repositories[Spring Data repositories]
    MySQL[(MySQL<br/>catalog, users, subscriptions,<br/>plans, policies, logs, outbox)]
    Redis[(Redis<br/>policy snapshots and counters)]
    Actuator[Actuator / Prometheus]

    Client --> Filters --> Controllers --> Services
    Services --> Repositories --> MySQL
    Filters --> Services
    Services --> Redis
    Services --> MySQL
    Client --> Actuator
    Actuator --> MySQL
    Actuator --> Redis
```

### Component responsibilities

- **Controllers** expose `/api` endpoints, validate request data and translate
  service results into HTTP responses. The health endpoint and Actuator are
  separate operational surfaces.
- **Servlet filters and Spring Security** establish correlation context,
  authenticate bearer tokens or API keys, apply API-key catalog limits, and
  enforce endpoint roles.
- **Services** implement catalog, lifecycle, version, user, key, subscription,
  plan, audit, and request-usage rules. Transactional service methods coordinate
  related MySQL updates.
- **Repositories and entities** map the domain to relational records. MySQL
  stores the durable state, including policy publication events.
- **Redis stores** hold active versioned policy snapshots and distributed
  counters. Lua scripts validate and update counters atomically.
- **Actuator and Micrometer** expose configured health and Prometheus endpoints.

## 4. Authentication and authorization

The application is stateless: it disables form login, HTTP Basic, and CSRF, and
does not create HTTP sessions.

### JWT authentication

`POST /api/auth/login` authenticates an email and password through Spring
Security. Passwords are checked using BCrypt. On success, the service issues a
signed bearer token with the email subject, authorities, issue time, and
expiration. JWT configuration requires a signing secret of at least 32 bytes;
the default token lifetime is 60 minutes.

For bearer-token requests, the JWT filter validates the token and reloads the
user by subject. Current enabled status and role authorities are obtained from
the user store, rather than relying solely on role claims in the token.

### API-key authentication

API keys use the `X-API-Key` header and are accepted only for `GET /api/apis`
and `GET /api/apis/{apiId}`. Supplying both `Authorization` and `X-API-Key`
causes a `400` response. The key contains a lookup identifier and a random
secret; the database stores a SHA-256 digest of the secret. Authentication
checks the digest, enabled owner, developer role, revocation state, and
expiration. The full presented key is returned only when it is created.

API keys do not provide general developer access to the management endpoints.
They are a narrower credential for catalog reads.

### RBAC

Spring Security enforces `ADMIN` and `DEVELOPER` roles at the HTTP boundary.
Administrators manage users and roles, API catalog entries and lifecycle,
versions, plans, reviews, operational logs, and dashboards. Developers manage
their own API keys and subscriptions and can inspect their own usage. Service
methods also check ownership for user-scoped operations.

Health and API login are public. Health endpoints are public but expose only
limited details; the Prometheus endpoint requires `ADMIN`. Other Actuator
routes are denied.

## 5. API lifecycle and version management

An API catalog record stores descriptive and endpoint metadata, including a
name, description, base URL, endpoint, HTTP method, a separate textual status,
and lifecycle state. New records begin in `DRAFT`; the textual status defaults
to `ACTIVE`.

Lifecycle changes are administrator-only and advance exactly one state:

```text
DRAFT -> PUBLISHED -> DEPRECATED -> RETIRED
```

Invalid transitions conflict, and a retired API cannot receive new versions or
subscriptions. Lifecycle is catalog governance metadata; it does not deploy,
route, or proxy upstream traffic.

Versions are separate records attached to an API. They capture a version label,
release notes, and version-specific API metadata, defaulting omitted metadata
from the parent API. Version labels must be unique within an API. Administrators
create versions; administrators and developers can read them. Deleting an API
is blocked while versions or subscription history exist.

## 6. Subscriptions and API plans

Developers request subscriptions for catalog APIs. A new request is `PENDING`;
duplicate developer/API subscriptions are rejected. Administrators review
pending requests as `APPROVED` or `REJECTED`. Approval assigns the active
`FREE` plan; rejection requires a reason. Developers may cancel only their own
pending subscriptions.

Administrators manage plans with a unique, immutable code, name, optional
description, daily request limit, and active flag. The supported plan codes are
`FREE`, `BASIC`, and `PREMIUM`. Only active plans can be newly assigned, and
only approved subscriptions can be assigned a plan. Deactivating a plan does
not remove it from subscriptions already using it.

## 7. Distributed rate limiting and daily quotas

Rate-limit enforcement applies to API-key catalog reads, not JWT requests or
upstream API execution:

- `GET /api/apis` uses the API key's configurable fixed-window policy.
- `GET /api/apis/{apiId}` uses that per-key policy and, when an approved
  subscription with an assigned plan applies, the subscription's daily quota.
- The daily quota is shared by the developer's API keys for that
  developer/API subscription. It resets at UTC midnight.
- For API-key callers, the catalog list is limited to APIs with an approved
  subscription, and a detail read requires an approved subscription.

Redis Lua scripts use Redis server time and update counters atomically, so
concurrent application instances share admission decisions. Per-key counters
expire at the end of their fixed window; subscription counters expire at the
end of the UTC day. When both limits apply, a request is admitted only if both
have capacity. A denied request is not counted as an admitted request.

Responses include `RateLimit-*` headers when the per-key policy is enabled and
`Subscription-RateLimit-*` headers when subscription quota enforcement
applies. Exceeded limits return `429` and `Retry-After`. Redis or policy-state
failures fail closed with `503`; rate-limited requests are not allowed through
when the enforcement state is unavailable.

Login attempts have a separate in-process limiter: it caps requests by client
IP and by IP/account pair using rolling windows. This limiter is not shared
between application instances.

## 8. Durable policy publication: MySQL outbox and Redis snapshots

Rate-limit policy changes and their publication events are written to MySQL in
the same transaction. The outbox contains a versioned snapshot payload and
SHA-256 payload hash. Events cover per-key policies and subscription quota
policies.

```mermaid
sequenceDiagram
    participant Admin as Admin / service operation
    participant MySQL
    participant Dispatcher as Scheduled outbox dispatcher
    participant Redis
    participant Request as Catalog request

    Admin->>MySQL: Update policy and insert outbox event (same transaction)
    Dispatcher->>MySQL: Claim due event with lease
    Dispatcher->>Redis: Run version-aware snapshot activation script
    Redis-->>Dispatcher: Active, superseded, or error
    Dispatcher->>MySQL: Mark published, retry, or failed
    Request->>Redis: Validate snapshot version and consume counter atomically
```

The dispatcher polls every second and processes at most 50 events per run.
Claims use a 30-second lease. Activation is idempotent for a matching version
and payload, rejects conflicting state, and will not replace a newer snapshot
with an older event. Retryable activation errors use exponential backoff; after
the configured attempt limit, an event is marked `FAILED`.

At startup, reconciliation creates missing key policies and enqueues missing
or current snapshots for keys and subscription quotas. Readiness remains down
until reconciliation is prepared and all current snapshots are published.
Until ready, API-key rate-limited catalog access and API-key creation fail
closed.

## 9. Observability

- The correlation filter accepts a valid `X-Correlation-ID` (1–64 ASCII
  letters, digits, `.`, `_`, or `-`), otherwise generates a UUID. It returns the
  selected ID in the response header and places it in SLF4J MDC for the request.
- The request logging filter wraps `/api/**` requests and persists request
  method, path, status, duration, client address, and authenticated username
  when available. API-key requests also record key usage and response status.
  Failures to persist these auxiliary records are logged as warnings and do
  not replace the request response.
- Actuator exposes health and Prometheus only. Health includes liveness and
  readiness probes; readiness checks application initialization, database,
  Redis, and policy snapshot readiness. Health details are restricted to
  authorized administrators.
- `/actuator/prometheus` requires the `ADMIN` role. API request logs and
  administrative audit records are also available through secured application
  endpoints.
- Error responses use a consistent JSON shape. Spring Boot fallback error
  responses are configured not to expose exception details or stack traces.

## 10. Request lifecycle

```mermaid
sequenceDiagram
    participant Client
    participant Correlation as Correlation filter
    participant Logging as API request logging filter
    participant Auth as JWT / API-key authentication
    participant Limit as API-key rate-limit filter
    participant RBAC as Role authorization
    participant API as Controller and service
    participant DB as MySQL
    participant Cache as Redis

    Client->>Correlation: HTTP request
    Correlation->>Logging: Set or generate correlation ID
    Logging->>Auth: Start request logging and continue
    Auth->>Auth: Authenticate JWT or eligible X-API-Key
    Auth->>Limit: Continue authenticated catalog read
    Limit->>Cache: Validate policy and consume applicable counters
    Cache-->>Limit: Allow, deny, or storage error
    Limit->>RBAC: Continue if admitted
    RBAC->>API: Continue if authorized
    API->>DB: Read/write domain data
    DB-->>API: Result
    API-->>Logging: Return response and record outcome
    Logging-->>Correlation: Finish request
    Correlation-->>Client: HTTP response with correlation ID
```

For API requests, the request-logging filter wraps downstream processing and
records the resulting status and duration. Invalid credentials produce
`401`; missing roles produce `403`; validation and domain errors are mapped to
structured responses. Rate-limit exhaustion produces `429`, while unavailable
rate-limit storage produces `503`.

## 11. Design decisions, failure handling, and limitations

- **Durable source of truth:** MySQL stores domain state and publication events;
  Redis is used for active snapshots and counters, which can be reconciled from
  MySQL at startup.
- **Version checks prevent stale policy activation:** Redis activation and
  counter scripts validate snapshot identity and version. Older events cannot
  overwrite newer snapshots, and invalid or conflicting state is treated as an
  enforcement failure.
- **Fail-closed enforcement:** If Redis, required snapshots, or rate-limit
  state are unavailable or invalid, catalog requests requiring API-key
  enforcement are rejected rather than admitted without a limit.
- **No upstream proxy or execution path:** API base URLs and endpoints are
  catalog metadata. The current backend does not relay requests to API
  providers, so its request logs and quotas do not represent provider-side
  execution.
- **Narrow API-key scope:** API keys authenticate only the two catalog-read
  routes described above. Subscription daily quota applies to API detail reads,
  not catalog listing.
- **Process-local login limiting:** Login attempt state is in memory, bounded
  per process, and lost on restart; it does not coordinate across instances.
- **Schema evolution:** Hibernate `ddl-auto=update` is configured, and the
  dependency set does not include a database migration tool. Production schema
  evolution therefore needs an operational process outside this application.
- **Redis topology:** The implementation uses multi-key Lua scripts and does
  not configure a Redis Cluster topology. Some script keys do not share a
  cluster hash tag, so Redis Cluster compatibility is not established; use of a
  clustered deployment should be validated before relying on atomic enforcement.
