# APIForge Demo Guide

## Project Overview

APIForge is a full-stack API management platform: a Java 21 / Spring Boot 4.2.0 REST backend with a React/Vite SPA frontend served by Nginx, backed by MySQL 8 and Redis 7, orchestrated with Docker Compose.

APIForge is an API management **catalog**, not an API gateway or proxy. It registers and catalogs APIs, manages developer subscriptions and API keys, enforces rate limits and quotas for catalog access, and provides audit logging and dashboards. It does **not** execute or proxy calls to upstream or remote APIs described by catalog entries.

Current plans: **Free Starter** and **Basic**.

## Prerequisites

- Docker Engine and Docker Compose
- Approximately 2 GB of memory available to Docker
- No paid services required; all images are public

## Docker Startup

From the project directory:

```powershell
# 1. Copy the environment template
copy .env.example .env

# 2. Replace placeholder values in .env with real secrets (never commit .env)

# 3. Start the stack
docker compose up -d --build
```

The backend and frontend wait for their dependencies to report healthy before
starting.

## Application URLs

All endpoints are available on host loopback (`127.0.0.1`) only:

| Application | URL |
|---|---|
| Frontend (Nginx + SPA) | `http://localhost/` |
| API through Nginx reverse proxy | `http://localhost/api/health` |
| Backend liveness | `http://localhost:8080/actuator/health/liveness` |
| Backend readiness | `http://localhost:8080/actuator/health/readiness` |
| Swagger UI (OpenAPI) | `http://localhost:8080/swagger-ui.html` |
| OpenAPI JSON | `http://localhost:8080/v3/api-docs` |

## Health Checks

```powershell
docker compose ps
```

All services should show `healthy`. The backend readiness endpoint returns `503` until startup initialization is complete.

## Admin Demo Workflow

Sign in as an `ADMIN` through `http://localhost/` (frontend redirects to `/admin` after login).

1. **Dashboard**: View API, user, and request totals at `/admin`.
2. **API Catalog**: Browse, create, update, or delete APIs at `/admin/apis`.
3. **API Details**: Inspect an individual API at `/admin/apis/{apiId}`.
4. **API Lifecycle**: Advance an API through `DRAFT → PUBLISHED → DEPRECATED → RETIRED` using `PATCH /api/apis/{apiId}/lifecycle`.
5. **Plans**: Create and manage `Free Starter` and `Basic` plans at `/admin/plans`.
6. **Subscriptions**: Approve or reject pending developer subscriptions at `/admin/subscriptions`.
7. **Assign Plans**: Assign a plan to an approved subscription via `PUT /api/subscriptions/{subscriptionId}/plan`.
8. **Users & Roles**: Provision users at `/admin/users`; manage role definitions
   through the `/api/roles` endpoints.
9. **Logs & Audit**: Review request logs and management audit events at `/admin/logs`.
10. **API Keys**: Revoke a user's API key with
    `DELETE /api/users/{userId}/api-keys/{apiKeyId}`.

## Developer Demo Workflow

Sign in as a `DEVELOPER` through `http://localhost/` (frontend redirects to `/developer` after login).

1. **Dashboard**: View your APIs, API keys, and subscriptions at `/developer`.
2. **API Catalog**: Browse available APIs at `/developer/apis`.
3. **API Details**: Inspect an individual API at `/developer/apis/{apiId}`.
4. **Subscriptions**: Request a subscription to an API via `POST /api/apis/{apiId}/subscriptions`.
5. **API Keys**: Create a read-only API key for catalog access at `/developer/api-keys` (secret shown once only).
6. **Usage Analytics**: Review your API key usage history and summary at `/developer/usage`.

## Key Features to Demonstrate

- **API registry** with lifecycle states (`DRAFT`, `PUBLISHED`, `DEPRECATED`, `RETIRED`)
- **Subscription requests** and admin approval/rejection
- **Plans**: `Free Starter` and `Basic` with daily request limits
- **API keys**: Hashed in storage, raw value shown only at creation
- **Rate limiting**: Per-key fixed-window and subscription daily quota, enforced through Redis
- **RBAC**: `ADMIN` and `DEVELOPER` roles with JWT authentication
- **Observability**: Request logs, audit logs, usage analytics, dashboard, Actuator health/metrics

## Shutdown

```powershell
# Stop containers, keep MySQL data volume
docker compose down
```

## Screenshots

No screenshots are currently included. See `docs/screenshots/README.md` for
the requested screens and safe capture guidance.

## Related Documentation

- Architecture: `docs/architecture.md`
- Detailed system architecture: `docs/architecture/system-architecture.md`
- Backup/restore: `scripts/backup-database.ps1` and the Persistent data section of the root README