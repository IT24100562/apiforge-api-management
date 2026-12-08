# APIForge Architecture

## Overview

APIForge is a full-stack API management platform consisting of a React/Vite SPA frontend served by Nginx, a Java 21 / Spring Boot 4.2.0 backend, MySQL 8 for durable data, Redis 7 for rate-limit counters and policy snapshots, and Docker Compose for orchestration.

APIForge is an API management **catalog**, not an API gateway or proxy. It does not execute or proxy calls to upstream or remote APIs described by catalog entries.

## Architecture Diagram

```mermaid
flowchart TB
    subgraph Client["Client (Browser)"]
        UI[React/Vite SPA]
    end

    subgraph Host["Host (published ports bound to 127.0.0.1)"]
        Nginx[Nginx<br/>Host port 80 / container port 8080<br/>loopback only]
        Backend[Spring Boot Backend<br/>Host port 8080 / container port 8080<br/>loopback only]
        MySQL[(MySQL 8<br/>Volume: apiforge_mysql_data)]
        Redis[(Redis 7)]
        Frontend_Net([frontend_net])
        Backend_Data_Net([backend_data_net<br/>internal])
    end

    UI -->|Same-origin /api| Nginx
    Nginx -->|Reverse proxy /api| Backend
    Backend -->|Durable data| MySQL
    Backend -->|Counters / snapshots| Redis
    Nginx -.->|Static assets| UI
    Nginx -.->|Network attachment| Frontend_Net
    Backend -.->|Network attachment| Frontend_Net
    Backend -.->|Network attachment| Backend_Data_Net
    MySQL -.->|Network attachment| Backend_Data_Net
    Redis -.->|Network attachment| Backend_Data_Net

    classDef external fill:#f9f,stroke:#333,stroke-width:2px;
    classDef internal fill:#bbf,stroke:#333,stroke-width:1px;
    classDef data fill:#bfb,stroke:#333,stroke-width:1px;
    classDef network fill:#fff,stroke:#666,stroke-dasharray: 5 5;

    class Client,UI external;
    class Nginx,Backend internal;
    class MySQL,Redis data;
    class Frontend_Net,Backend_Data_Net network;
```

## Network Boundaries

| Boundary | Services | Access |
|---|---|---|
| Host loopback (127.0.0.1) | Nginx (port 80), Backend (port 8080) | Published to host |
| `frontend_net` | Nginx, Backend | Same-origin SPA + API reverse proxy |
| `backend_data_net` (internal) | Backend, MySQL, Redis | Not published; frontend cannot access |

## Request Flow

1. **Browser** loads the SPA from Nginx on `http://localhost/`.
2. **Browser** makes API calls to same-origin `/api/*` routes.
3. **Nginx** reverse-proxies `/api/*` to the Spring Boot backend on the internal `backend_data_net`.
4. **Backend** authenticates via JWT (`Authorization: Bearer`) or API key (`X-API-Key`) for catalog reads only.
5. **Backend** enforces role-based access control (`ADMIN` / `DEVELOPER`).
6. **Backend** reads/writes MySQL for durable state and Redis for rate-limit counters.
7. **Catalog access only** — the backend never forwards requests to upstream URLs listed in catalog entries.

## Security Summary

- All containers run as non-root users.
- Backend and frontend use read-only root filesystems, `cap_drop: ALL`, and `no-new-privileges:true`.
- MySQL and Redis use `no-new-privileges:true`.
- Frontend has no `cap_add`.
- MySQL and Redis are not published to host ports.
- Backend and frontend bind to loopback only.

## Related Documentation

- Existing detailed architecture: `docs/architecture/system-architecture.md`
- Demo guide: `docs/demo-guide.md`