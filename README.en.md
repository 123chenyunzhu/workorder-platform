# Workorder Platform

English | [简体中文](README.md)

A ticket & customer management back office that actually runs in production: employees file tickets, agents claim and resolve them, admins dispatch. Every transition goes through an explicit state machine guarded by role checks, optimistic locking and a full activity timeline. The list view and the Excel export share one query object, so what you filter is what you get.

Spring Boot 3 + MyBatis-Plus + MySQL + Flyway on the backend, Vue 3 + Element Plus on the front end. One `docker compose up` brings up the whole stack; GitHub Actions runs **101 automated tests** plus a **16-check read-only smoke suite** against the deployed instance every day.

[![CI](https://github.com/123chenyunzhu/workorder-platform/actions/workflows/ci.yml/badge.svg)](https://github.com/123chenyunzhu/workorder-platform/actions/workflows/ci.yml)
[![Smoke](https://github.com/123chenyunzhu/workorder-platform/actions/workflows/smoke.yml/badge.svg)](https://github.com/123chenyunzhu/workorder-platform/actions/workflows/smoke.yml)

---

## Live demo

**https://workorder-platform-production.up.railway.app**

Front end and API are packaged into a single image (Spring Boot serves both the SPA and `/api`), so there is one URL for everything:

| Entry point | URL |
|---|---|
| App (login → ticket list) | https://workorder-platform-production.up.railway.app |
| API docs (Swagger UI) | https://workorder-platform-production.up.railway.app/swagger-ui/index.html |
| Health check | https://workorder-platform-production.up.railway.app/actuator/health |

Demo accounts (seeded by Flyway):

| Account | Password | Role | Can do |
|---|---|---|---|
| `admin` | `Admin@123` | ADMIN | Everything: assign, cancel, reopen, manage users and customers |
| `agent1` | `Agent@123` | AGENT | Claim tickets, submit resolutions, work on assigned tickets |
| `agent2` | `Agent@123` | AGENT | Same, for demonstrating reassignment and queues |
| `employee1` | `Emp@123` | EMPLOYEE | File tickets, cancel pending ones, confirm or reject resolutions |
| `employee2` | `Emp@123` | EMPLOYEE | Same |

Hosting caveats, so nothing surprises you:

- Runs on a **free** Railway instance (1 replica, no custom domain); the database is **TiDB Cloud Starter** (MySQL-compatible, Tokyo).
- App and database sit in **different regions** (Virginia ↔ Tokyo), and the free database recycles idle connections — a cold request spends ~10s establishing the TLS connection, then consecutive calls are sub-second. A real deployment would co-locate them; this is the trade-off for "no credit card, no cost".
- Free tiers expire. `render.yaml` (Render, Singapore) and `deploy/Dockerfile` are already in the repo — switching hosts is an env-var exercise, not a rewrite.
- First hit after idling takes ~30s. Hit `/actuator/health` once before you start clicking.

## Screenshots

Login (demo accounts can be filled with one click):

![Login](docs/screenshots/01-login.png)

Ticket list — filters, pagination, export and creation on one screen:

![Ticket list](docs/screenshots/02-ticket-list.png)

Ticket detail — fields, resolution, full timeline. The action buttons are driven by `allowedActions` returned by the API, so each role sees a different set:

![Ticket detail](docs/screenshots/03-ticket-detail.png)

---

## The nine requirements, and where each one lives

| # | Requirement | Where it lives | How to verify |
|---|---|---|---|
| 1 | JWT auth + role-based access | `auth/`: `AuthService` issues HS256 tokens, `JwtAuthenticationFilter` parses them into the `SecurityContext`, `SecurityConfig` holds URL rules, `@PreAuthorize` guards methods | Any `/api/**` without a token → 401; EMPLOYEE calling `/api/users` → 403 |
| 2 | Pagination + multi-criteria filtering | `ticket/TicketFilter` normalizes status, priority, category, customer, assignee, keyword, date range, sort whitelist and page bounds in one place, then translates to a MyBatis-Plus wrapper | `GET /api/tickets?status=IN_PROGRESS&page=1&size=10`; illegal `status` / `sortBy` / `page` / `size` → 400 |
| 3 | Ticket lifecycle | `ticket/TicketTransition`: 7 edges, role guards, preconditions (e.g. RESOLVE must carry a resolution), backed by a `version` column and a `ticket_activity` timeline | See the state machine below; illegal jumps → 409 / 403 |
| 4 | Uniform response envelope + global error handling | `common/ApiResponse` (`code/message/data/traceId`), `ErrorCode` enum, `GlobalExceptionHandler` (`@RestControllerAdvice`), `TraceIdFilter` | Every error has the same shape, and `traceId` ties it to the server log |
| 5 | Bean validation | Bean Validation + `Create`/`Update` groups + a custom `@EnumValue` validator | `{"title":""}` → 400 with field-level errors |
| 6 | Excel export | `ticket/export/TicketExportService` reuses the list's `TicketFilter`, streams through EasyExcel; over 5000 rows it rejects instead of truncating | Export after filtering: row count matches the filtered result |
| 7 | One-command Docker Compose | `infra/docker-compose.yml`: MySQL 8.4 + backend + Nginx front end, health checks and startup ordering, Flyway creates and seeds the schema | `docker compose up -d` on a clean machine, then log in |
| 8 | A reachable deployment | Single image on Railway + TiDB Cloud Starter, same-origin front end (see *Deploy*) | Open the live URL → log in → file a ticket → transition it → export |
| 9 | Automated tests + CI | 101 tests (14 of them MockMvc); GitHub Actions runs `./mvnw -B verify`, `docker compose config` and a real image build | Actions badge; locally `cd backend && ./mvnw verify` |

## Stack

**Backend** — JDK 21 · Spring Boot 3.5 · Spring Security · MyBatis-Plus 3.5 (pagination, optimistic locking, logical delete) · MySQL 8.4 · Flyway · jjwt 0.13 · EasyExcel 4 · springdoc-openapi · JUnit 5 + Mockito + MockMvc

**Front end** — Vue 3.5 · Vite 5 · Element Plus 2.8 · Pinia · Vue Router 4 · axios (one interceptor handles 401/403/400/409)

**Tooling** — Maven Wrapper · multi-stage Docker build (runs as non-root) · Nginx · GitHub Actions

## Architecture

```
Browser
  └─ Vue 3 + Element Plus (Pinia keeps token/user, one axios interceptor maps every error code)
       │  /api/**  Authorization: Bearer <JWT>
Spring Boot
  ├─ TraceIdFilter → JwtAuthenticationFilter → Controller
  ├─ auth      who you are        login, JWT, roles, /users
  ├─ ticket    what you may do    state machine, access policy, optimistic lock, export
  ├─ customer  master data        soft delete, name uniqueness
  └─ common    ApiResponse / ErrorCode / global exception handler / traceId / validators
MySQL 8.4  (Flyway owns DDL and seed data)
  sys_user · customer · ticket · ticket_activity
```

Modules are split by **business domain**, not by `controller/service/mapper` layers:

- `ticket` is a deep module: it exposes `TicketService` plus query/export entry points, and hides the state machine, role guards, optimistic locking and timeline inside. Adding one transition means one enum row in `TicketTransition` and a parameterized test — the service does not change.
- `auth` answers "who is this", never "may they do this". Authorization belongs to the domain that owns the rule: the transition table for ticket flow, `@PreAuthorize` on controllers for the rest.
- `common` collects cross-cutting concerns: response envelope, error codes, global exception handling, trace id, custom validators.

Design rationale in [`docs/adr/0001-explicit-ticket-transition-table.md`](docs/adr/0001-explicit-ticket-transition-table.md); vocabulary in [`GLOSSARY.md`](GLOSSARY.md) (Chinese).

## Ticket state machine

```mermaid
stateDiagram-v2
    [*] --> PENDING: employee submits
    PENDING --> IN_PROGRESS: CLAIM (agent/admin)
    PENDING --> CANCELLED: CANCEL_PENDING (reporter/admin)
    IN_PROGRESS --> RESOLVED: RESOLVE (agent/admin, resolution required)
    IN_PROGRESS --> CANCELLED: CANCEL_IN_PROGRESS (admin only)
    RESOLVED --> CLOSED: CONFIRM (reporter/admin)
    RESOLVED --> IN_PROGRESS: REJECT (reporter rejects the resolution)
    CLOSED --> IN_PROGRESS: REOPEN (admin only)
    CANCELLED --> [*]
    CLOSED --> [*]
```

| Action | From → To | Allowed roles | Precondition |
|---|---|---|---|
| `CLAIM` | PENDING → IN_PROGRESS | AGENT / ADMIN | `assigneeId` required when nobody is assigned |
| `CANCEL_PENDING` | PENDING → CANCELLED | EMPLOYEE / ADMIN | Reporter only (ADMIN excepted) |
| `RESOLVE` | IN_PROGRESS → RESOLVED | AGENT / ADMIN | `resolution` text required |
| `CANCEL_IN_PROGRESS` | IN_PROGRESS → CANCELLED | ADMIN | — |
| `CONFIRM` | RESOLVED → CLOSED | EMPLOYEE / ADMIN | Reporter only (ADMIN excepted) |
| `REJECT` | RESOLVED → IN_PROGRESS | EMPLOYEE / ADMIN | rejection note required |
| `REOPEN` | CLOSED → IN_PROGRESS | ADMIN | — |

`TicketTransition.between(from, to)` is the single source of truth. The service contains no `if (status == ... && role == ...)`. The detail endpoint returns `allowedActions`, and the UI renders buttons from that list — so the front end cannot drift from the backend's idea of who may do what.

Concurrency: `ticket.version` plus the MyBatis-Plus optimistic-lock plugin. If two people push the same ticket forward, the second one gets 409 and a "modified by someone else, please refresh" message instead of silently overwriting the first.

## API

Every response uses the same envelope:

```json
{ "code": 0, "message": "ok", "data": { }, "traceId": "8f3c1d2e" }
```

| Method | Path | Purpose | Access |
|---|---|---|---|
| POST | `/api/auth/login` | Log in, returns JWT + user | anonymous |
| GET | `/api/auth/me` | Current user | authenticated |
| GET | `/api/tickets` | Paged, filtered query (`status`/`priority`/`category`/`customerId`/`assigneeId`/`keyword`/`createdFrom`/`createdTo`/`sortBy`/`sortDir`) | authenticated (EMPLOYEE sees only their own) |
| GET | `/api/tickets/{id}` | Detail: fields + timeline + `allowedActions` | authenticated |
| POST | `/api/tickets` | Create a ticket | authenticated |
| POST | `/api/tickets/{id}/assign` | Assign / claim | AGENT / ADMIN |
| POST | `/api/tickets/{id}/transitions` | Transition (`targetStatus` + `resolution` / `note`) | per transition table |
| POST | `/api/tickets/{id}/comments` | Add a comment (recorded on the timeline) | authenticated |
| GET | `/api/tickets/export` | Excel export with the same filters | AGENT / ADMIN |
| GET/POST/PUT | `/api/customers`, `/api/customers/{id}` | Customer master data (soft delete) | read: authenticated, write: ADMIN |
| GET/POST/PUT | `/api/users`, `/api/users/{id}` | User management | ADMIN |
| GET | `/actuator/health` | Health probe | anonymous |
| GET | `/swagger-ui.html` | Interactive API docs | anonymous |

Error codes: `400` validation/business rule (with field-level detail), `401` unauthenticated, `403` forbidden, `404` not found, `409` illegal transition or optimistic-lock conflict, `500` unexpected (only a trace id goes back — never a stack trace).

## Run locally

### Option A — Docker Compose (database + backend + front end in one command)

```bash
cd infra
cp .env.example .env          # change passwords / JWT secret if you like
docker compose up -d --build
```

- Front end: http://localhost:8081
- Backend: http://localhost:8080, Swagger at http://localhost:8080/swagger-ui.html
- MySQL on 3306; on first start Flyway creates the schema and seeds the demo data.

### Option B — Local development (IDE + your own MySQL)

```bash
# 1. database
mysql -uroot -p -e "CREATE DATABASE workorder DEFAULT CHARSET utf8mb4;"
mysql -uroot -p -e "CREATE USER 'workorder'@'%' IDENTIFIED BY 'workorder'; GRANT ALL ON workorder.* TO 'workorder'@'%';"

# 2. backend (Flyway migrates on startup)
cd backend && ./mvnw spring-boot:run

# 3. front end
cd frontend && npm install && npm run dev   # http://localhost:5173, /api proxied to 8080
```

Configuration (all have local defaults; production **must** override `JWT_SECRET`):

| Variable | Meaning | Default |
|---|---|---|
| `DB_URL` / `DB_USERNAME` / `DB_PASSWORD` | Datasource | `jdbc:mysql://localhost:3306/workorder` / `workorder` / `workorder` |
| `JWT_SECRET` | HS256 key, ≥32 bytes | placeholder for local dev |
| `JWT_TTL` | Token lifetime (ISO-8601) | `PT8H` |
| `CORS_ALLOWED_ORIGINS` | Allowed origins, comma separated | `http://localhost:5173,http://localhost:4173` |
| `DB_POOL_SIZE` | HikariCP max pool | `10` (`3`–`5` on free tiers) |
| `DB_CONNECTION_TIMEOUT` | Connection timeout (ms) | `10000` (`60000` is safer against a cross-region database) |
| `SERVER_PORT` / `PORT` | Port; platforms inject `PORT` | `8080` |

## Deploy

The real topology is **one Docker image (Spring Boot serves the SPA and the API) + a hosted MySQL (TiDB Cloud Starter) + a container platform (Railway/Render)** — no servers to babysit.

`deploy/Dockerfile` builds in three stages: Node builds the front end → Maven packages the backend with `dist` copied into `classpath:/static` → JRE runtime. One process, one port; no separate static host, no CORS for the SPA. `SpaFallbackConfig` falls back to `index.html` for unmatched front-end routes, while `SecurityConfig` still requires authentication for `/api/**` and leaves other GETs open.

Steps for this live instance (all already wired in the repo):

1. **Database**: create a TiDB Cloud Starter instance (AWS Tokyo, free 5 GiB / 50M RU, no credit card), copy `host/port/user/password` from the Connect panel (the public endpoint enforces TLS), run `CREATE DATABASE workorder` once — the schema is Flyway's job.
2. **Container platform**: create a service pointing at this repo, build with `deploy/Dockerfile` (`railway.json` and `render.yaml` are included).
3. **Environment**: inject the variables above. `DB_URL` looks like `jdbc:mysql://<host>:4000/workorder?sslMode=REQUIRED&serverTimezone=UTC&characterEncoding=UTF-8`; use the platform-provided `PORT`; health check `/actuator/health`; then generate a domain.
4. **Cross-region gotcha**: a free database recycles idle connections and TLS handshakes take seconds, so widen `DB_CONNECTION_TIMEOUT` (10s by default, 60s is steadier in the cloud) and raise Hikari's `minimum-idle` / `keepalive-time` so the pool stays warm.
5. **Alternative**: any VPS with `docker compose up -d` behind Caddy/Nginx for automatic HTTPS — no code changes.

### When a migration fails (a real incident, kept as a runbook)

If the container is killed mid-migration, `flyway_schema_history` keeps a row with `success = 0`, and **every subsequent start fails during validation**, before the app can even boot:

```text
FlywayValidateException: Detected failed migration to version 3 (ticket idempotency)
```

The fix is to clean the failed row and replay. This repo ships a switch that is only active under a profile:

```bash
SPRING_PROFILES_ACTIVE=flyway-repair   # add, deploy once, then remove the variable and deploy again
```

It calls `flyway.repair()` → `flyway.migrate()`. **Do not leave it on**: an automatic repair also papers over genuine schema drift, which then surfaces much later.

That incident exposed a second problem: `V3` was originally a single `ALTER TABLE ... ADD COLUMN ..., ADD UNIQUE KEY (...client_request_id...)`. MySQL 8 accepts it; **TiDB rejects it with `Error 1072 column does not exist: client_request_id`** — the same statement cannot index a column it is adding. It is now three separate statements. Lesson: passing on local Docker Compose does not mean passing on the engine you deploy to.

## Tests

```bash
cd backend && ./mvnw verify
```

**101 tests, all green** (`Tests run: 101, Failures: 0, Errors: 0`):

| Test class | Count | Covers |
|---|---|---|
| `TicketTransitionTest` | 27 | 7 legal edges, illegal edges, role guards, terminal states |
| `TicketServiceTest` | 11 | Submit, ticket-number uniqueness (no collision past 10k tickets/day), assign, required resolution, reject, close, reopen, optimistic-lock conflict, timeline |
| `TicketFilterTest` | 15 | Normalization, enum/sort/page violations → 400, keyword trimming, data boundary pushed into SQL, export ignores paging |
| `TicketPresenterTest` | 5 | Batch name lookup for a page (one query), timeline operator enrichment, actions computed by the policy, empty page issues no query |
| `TicketAccessPolicyTest` | 12 | Data boundary, visibility, ownership, assign/reassign rules, per-role actions |
| `JwtServiceTest` | 4 | Issue/parse, expiry, tampering, role claim |
| `JwtAuthenticationFilterTest` | 4 | Valid token, missing token, invalid token, a still-valid token of a disabled account |
| `CustomerServiceTest` | 4 | Create, update, soft delete, unique name |
| `TicketExcelRowTest` | 2 | Field mapping, enums rendered as Chinese labels |
| `TicketExportServiceTest` | 2 | Write with EasyExcel, read back and assert rows and cells |
| `TicketControllerTest` | 11 | MockMvc: auth state, paging, illegal enum/sort/page size → 400, detail 404, create 400, transition 403/409, export content type |
| `AuthControllerTest` | 3 | MockMvc: login, wrong password, `/me` |
| `ApplicationContextTest` | 1 | Boots the whole bean graph once (H2 in-memory, Flyway off) — catches the "unit tests green, production won't start" wiring order |

CI (`.github/workflows/ci.yml`): the `backend` job runs `./mvnw -B verify` and uploads the surefire report; the `docker` job validates `docker compose config` and builds the backend image for real.

Beyond unit/slice tests, one end-to-end pass was done on a real stack (JDK 21 + a MySQL-protocol database, Flyway creating and seeding the schema):

| Scenario | Result |
|---|---|
| Employee files → agent claims → resolution → reporter confirms | `PENDING → IN_PROGRESS → RESOLVED → CLOSED`, 4 timeline entries |
| `/api/tickets` without a token | `401` |
| Employee calls `/api/users` | `403` |
| Transitioning an already-closed ticket | `409` |
| Empty title + illegal enum | `400` with field-level errors |
| Export with `status=PENDING` | `200`, `application/vnd.openxmlformats…`, 4 KB xlsx |

### Read-only smoke suite (`scripts/smoke.mjs`)

Unit tests prove the code is right; they cannot prove **the thing you deployed still works**. `scripts/smoke.mjs` drives the live instance over real HTTP with 16 **read-only** checks — it never creates or transitions a ticket, so demo data stays clean:

```bash
BASE_URL=https://workorder-platform-production.up.railway.app node scripts/smoke.mjs
node scripts/smoke.mjs login      # run only the cases whose name matches a keyword
```

It tests the contract, not the implementation: page-size ceiling of 100, sort whitelist, enum validation, keyword filtering that actually filters, detail returning `allowedActions` and a timeline, a reporter unable to read someone else's ticket (403), an export that is a genuine xlsx (it checks the ZIP magic bytes — trusting `Content-Type` alone would count an HTML error page as success), 401 without a token. Failures carry the `traceId`.

The `health` case retries on its own (free-instance cold start, cross-region jitter); every other case fails for real — no retries, so a flaky run cannot be laundered into green.

`.github/workflows/smoke.yml` runs it daily at 09:00 Beijing time (`cron '0 1 * * *'`), serialized by `concurrency`, with `SMOKE_COLDSTART_RETRIES=10` to absorb cold starts. It also supports manual dispatch (Actions → Smoke → Run workflow) with a `base_url` input, so you can verify a fresh deployment.

It deliberately does **not** run on push: this project deploys by hand, so at push time the live instance is still the previous build — green there would prove nothing about the new commit.

> The workflow file was uploaded through the GitHub web UI: the push token only carries the `repo` scope, and GitHub rejects writing `.github/workflows/*` through the API (`POST /git/trees` returns 404 for that path, 200 for any other path in the same request).

Measured 2026-12-01: **16/16, 25.5s** from a laptop against the live instance, and **16/16, 19.1s** in a manual Actions run (27s job wall time).

## Repository layout

```
workorder-platform/
├── backend/
│   ├── src/main/java/com/workorder/
│   │   ├── common/      # ApiResponse, ErrorCode, global exception handler, traceId, @EnumValue
│   │   ├── auth/        # users, roles, JWT, SecurityConfig, /auth and /users
│   │   ├── customer/    # customer master data
│   │   ├── ticket/      # ticket aggregate: state machine, timeline, query, export
│   │   └── infra/       # MyBatis-Plus config, Clock bean
│   ├── src/main/resources/
│   │   ├── application.yml
│   │   └── db/migration/ # V1__schema.sql, V2__seed.sql, V3__ticket_idempotency.sql
│   ├── src/test/java/    # 101 tests
│   └── Dockerfile
├── frontend/            # Vue 3 + Vite (login, ticket list, ticket detail, customers, users)
├── scripts/smoke.mjs    # read-only smoke suite (Node 20, zero dependencies)
├── .github/workflows/   # ci.yml (tests + image build), smoke.yml (daily live check)
├── infra/docker-compose.yml
├── docs/adr/            # architecture decision records
├── GLOSSARY.md          # domain vocabulary
└── PLAN.md              # schedule, acceptance criteria, risks
```

## Design decisions worth defending

- **An explicit transition table instead of `if/else` in the service.** The seven edges are enumerable, so they are data. A new transition is one enum row plus a parameterized test; the UI derives its buttons from `allowedActions` rather than duplicating the rules in JavaScript.
- **"Who may see / who may act" lives in one policy module** (`TicketAccessPolicy`): data boundary, visibility, ownership, assign/reassign rules and the `allowedActions` list all come from there. The service has no `if (role == ...)` left.
- **Ticket numbers (`WO-yyyyMMdd-0001`) are filled in after insert**: take the auto-increment id, then format. The back-fill uses a `LambdaUpdate` without a version condition so it does not disturb the optimistic-lock counter. Uniqueness comes from the id itself — the sequence is never taken modulo a fixed width, which would collide after 10k tickets in one day.
- **Export and list share `TicketFilter`**: what you filtered is what you export — the classic "filtered the list, exported everything" bug cannot happen. Over 5000 rows the request is rejected, not silently truncated.
- **`PageResult` is decoupled from MyBatis-Plus `IPage`**: the public contract does not change when the ORM does.
- **Every response carries a `traceId`**: the UI asks the user to quote it, and the backend finds the request via `%X{traceId}` in the logs.
- **Element Plus components are registered on demand**: 31 components and 3 icons, with only `theme-chalk/base.css` plus the matching `el-*.css`. First-load JS 1.29 MB → 701 KB, CSS 365 KB → 178 KB. The cost is that a new component must be added to both the component list and the style list in `main.js`.
- **Below 768px the table is replaced, not made responsive**: the table is hidden and each ticket becomes a card (number, status, title, priority/category/customer/assignee, time); advanced filters collapse into a "Filters" button carrying a count of active filters; the sidebar becomes a bottom tab bar. The desktop layout is untouched. A six-column table at 375px is unusable no matter how well it scrolls, while a card shows every field of a ticket at a glance.

## Known limitations

- No attachments, SLA timers, email notifications or approval workflows (listed under "explicitly out of scope" in `GLOSSARY.md`).
- The free instance cold-starts; the first screen can wait ~30s. Hit `/actuator/health` before a demo — a cached SPA shell returning 200 does not prove the backend is up, only a successful login does (see `docs/DEMO.md`).
- Front-end routes are already split with `import()`. The remaining 701 KB is mostly the Vue/Element Plus/Router runtime; a single-page app cannot shrink much further.
- The ≤768px layout has not been verified on a physical device: iOS Safari's software keyboard, `100vh` and `env(safe-area-inset-*)` behavior were only checked in desktop viewport emulation (320/375/390/768).

## Further reading

- [`docs/DEMO.md`](docs/DEMO.md) — 3-minute and 90-second demo scripts, plus a pre-demo checklist (Chinese)
- [`docs/INTERVIEW.md`](docs/INTERVIEW.md) — 30s / 90s / 5-minute explanations (Chinese)
- [`docs/adr/0001-explicit-ticket-transition-table.md`](docs/adr/0001-explicit-ticket-transition-table.md) — why the state machine is a table
