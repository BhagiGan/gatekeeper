# Gatekeeper — Distributed Multi-Tenant Smart API Gateway

A 3-microservice **Java 21 + Spring Boot 4.1.1** API Gateway platform featuring a MySQL/Flyway control plane, Redis-backed rate limiting & idempotency, real-time Kafka route configuration syncing, and MongoDB request analytics.

## Architecture

```
                     ┌──────────────────────────┐
                     │  api-management-service  │  (Port 8081)
                     │  MySQL + Flyway + JPA    │
                     │  JWT/RBAC + AOP Audit    │
                     └────────────┬─────────────┘
                                  │
       Bootstrap Sync (/api/internal/gateway/routes)
       + Kafka Topic: gatekeeper.route-config.events
                                  ▼
Client ──► ┌─────────────────────────────────────────────┐
           │            smart-gateway-service            │  (Port 8080)
           │  /gw/{orgSlug}/** Dynamic Proxy + Headers   │
           │  Redis Lua Rate Limiter + Idempotency Cache │
           └──────────────────────┬──────────────────────┘
                                  │
       Kafka Topic: gatekeeper.access-events
                                  ▼
                     ┌──────────────────────────┐
                     │    analytics-service     │  (Port 8082)
                     │  MongoDB + Aggregations  │
                     └──────────────────────────┘
```

## Microservices & Key Features

1. **`api-management-service` (Control Plane — `:8081`)**
   - **JWT + RBAC Security:** Stateless `HS256` JWT authentication (`PLATFORM_ADMIN`, `TENANT_ADMIN`, `GATEWAY_SERVICE`) with tenant isolation.
   - **Route Versioning & Snapshots:** Every route create, update, toggle, or delete increments `configuration_version`, saves a JSON snapshot to `route_configuration_versions`, and emits a Kafka config event.
   - **Flyway Migrations:** Schema and role/bootstrap seeds managed via `V1`–`V3` SQL migrations with `ddl-auto=validate`.
   - **AOP Audit Trail:** `@Audited` aspect (`ControlPlaneAuditAspect`) persists actor, duration, correlation ID, and outcome into `control_plane_audit_records`.
   - **CI/CD:** Includes a multi-stage `Jenkinsfile` (`Compile` → `Tests` → `Package` → `Deploy` → `Smoke Test`).

2. **`smart-gateway-service` (Data Plane — `:8080`)**
   - **Dynamic Multi-Tenant Routing:** Matches `/gw/{orgSlug}/**` against active tenant routes using Ant-style specificity ordering with version-guarded Kafka hot-reload.
   - **Atomic Redis Rate Limiting:** Lua script (`INCR` + `EXPIRE`) enforces per-org, per-route, per-IP `requestsPerMinute` limits and returns `429` with `X-RateLimit-*` and `Retry-After` headers.
   - **Idempotency Cache:** Caches `POST`/`PUT`/`PATCH` responses in Redis keyed by `Idempotency-Key` (5-minute TTL) and replays with `X-Idempotent-Replay: true`.
   - **Header Transformation & Timeouts:** Applies `REQUEST` / `RESPONSE` `ADD`/`SET`/`REMOVE` header rules, strips hop-by-hop headers, enforces per-route `responseTimeoutMs`, and streams access telemetry to Kafka.

3. **`analytics-service` (Observability — `:8082`)**
   - **Async Event Ingestion:** Consumes `gatekeeper.access-events` from Kafka into indexed MongoDB documents (`gateway_access_logs`).
   - **Metrics API:** Computes total requests, error count/rate, `429` rate-limit count, idempotent replays, average & p95 latency, and top routes (`GET /api/analytics/summary`, `GET /api/analytics/logs`).

## Running with Docker Compose

```bash
docker compose up --build
```

## Running Tests Locally (Requires JDK 21)

Each service includes `./mvnw` and JUnit 5 / MockMvc / Mockito tests (with H2 in MySQL mode for `api-management-service`):

```bash
cd api-management-service && ./mvnw test
cd ../smart-gateway-service && ./mvnw test
cd ../analytics-service && ./mvnw test
```
