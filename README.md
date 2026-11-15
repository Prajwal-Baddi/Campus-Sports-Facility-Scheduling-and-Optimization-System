# Campus Sports Facility Scheduling and Optimization System

Backend for scheduling campus sports facilities (football, cricket, badminton, basketball, table tennis)
for students, faculty/staff, institutional events and administrators.

> **Status:** all source, tests and documentation have been written, but **nothing has been compiled or
> run yet**. Follow [docs/SETUP.md](docs/SETUP.md); expect to fix a few compile errors on the first build.

## Architecture

One Spring Boot application (Java 21, Spring Boot 3.5.x, Maven) with four logical engines. They are
packages, not microservices.

| Engine | Package | Responsibility |
|---|---|---|
| **E1 — Web Interaction & Access Control Engine** | `engine.wt` | REST controllers, DTOs, JWT authentication, role-based access, validation, pagination, error envelope |
| **E2 — Resource Allocation and Optimization** | `engine.daa` | Request validation, half-open interval conflict detection, free-window and alternative-slot generation, alternative ranking, priority policy and override rules, batch optimization (weighted interval scheduling by dynamic programming) |
| **E3 — Concurrency and Resource Management** | `engine.os` | Facility-row locking, lock ordering, transaction orchestration with retry, consistency checks, booking/cancel/reschedule/override workflows |
| **E4 — Scheduling Data and Transaction Management** | `engine.dbms` | Entities, repositories, specifications, projections, Flyway migrations, audit logging |

Other packages: `config` (security, JPA, clock, OpenAPI), `common` (enums, responses, exceptions,
validators), `dataset` (CSV importer), `benchmark` (benchmark runner).

## Key rules

- **Intervals are half-open** `[start, end)`. Two bookings on the same facility and date conflict when
  `requestedStart < existingEnd && existingStart < requestedEnd`. Adjacent bookings are allowed.
- **Only `CONFIRMED` bookings block a slot.** `CANCELLED`, `DISPLACED`, `COMPLETED` and `NO_SHOW` do not.
- **Priority weights** (configurable): student 10, faculty/staff 20, institutional event 30, others 5.
- **Which role may book which category** is a fixed table in `PriorityPolicy`: students may book
  `STUDENT` and `OTHERS`; faculty/staff also `FACULTY_STAFF`; administrators every category.
- **Overrides never displace "everything".** A priority override needs an allowed admin role, a written reason
  (at least 20 characters), a strictly higher weight than every displaced booking, at most 3 displaced
  bookings, and at least 120 minutes of notice before each displaced booking. Every granted override is
  audited; rejected attempts are audited independently.

## Concurrency strategy (E3)

1. Validate the request before opening a transaction.
2. Open a transaction at `READ_COMMITTED`; set a PostgreSQL `lock_timeout` (transaction-local).
3. Lock the **facility row** (`SELECT ... FOR UPDATE`). This serializes every change to that facility's bookings.
   Facilities are always locked in ascending id order, then bookings.
4. **Re-read** facility state, maintenance windows and bookings under the lock, decide, write, and write audit rows.
5. Commit; any exception rolls back everything. Lock timeouts, deadlocks and version conflicts are retried with
   jittered backoff; validation errors and booking conflicts never are.

Safety nets: `@Version` on bookings and facilities, and a unique constraint on
`(facility_id, booking_date, active_slot_start)` that rejects two confirmed bookings with the same start.

**Database-specific notes**
- Lock waits are bounded by `lock_timeout` on **PostgreSQL only**. On other databases they are bounded only by
  `spring.transaction.default-timeout`.
- The re-read relies on `READ_COMMITTED`. It would not hold under `REPEATABLE READ` or `SERIALIZABLE`.
- The unique constraint cannot detect *partial* overlaps (10:00–11:00 against 10:30–11:30); the facility lock does.
  Optional PostgreSQL-only hardening (not in the Flyway migrations, because the test profile uses H2; **untested**,
  try it on a copy first):
  ```sql
  CREATE EXTENSION IF NOT EXISTS btree_gist;
  ALTER TABLE bookings ADD CONSTRAINT ex_bookings_no_overlap EXCLUDE USING gist (
      facility_id WITH =,
      tsrange(booking_date + start_time, booking_date + end_time) WITH &&
  ) WHERE (status = 'CONFIRMED');
  ```
- Each rejected-override audit write uses a second connection, so keep `DB_POOL_SIZE` well above the number of
  concurrent booking requests.

## Configuration

Secrets and connection details come from environment variables (see `.env.example`). Spring Boot does not read
`.env` by itself; export the variables (`set -a; source .env; set +a`) or use your IDE run configuration.

| Variable | Purpose | Default |
|---|---|---|
| `SPRING_PROFILES_ACTIVE` | `dev` or `prod` | `dev` |
| `SERVER_PORT` | HTTP port | `8080` |
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | PostgreSQL connection | dev defaults only in the `dev` profile |
| `DB_POOL_SIZE` | Connection pool size | `10` |
| `JWT_SECRET` | HMAC secret, at least 32 bytes | dev default only in the `dev` profile |
| `JWT_EXPIRATION_MINUTES`, `JWT_ISSUER` | Token lifetime and issuer | `60`, `campus-scheduling` |
| `CORS_ALLOWED_ORIGINS` | Comma-separated browser origins | `http://localhost:3000` |
| `SWAGGER_ENABLED` | Swagger UI and `/v3/api-docs` | `true` in dev, `false` otherwise |
| `APP_SCHEDULING_TIMEZONE` | IANA zone of the campus, for example `Asia/Kolkata` | server default |
| `BOOKING_MAX_RETRY_ATTEMPTS` | Attempts per transactional operation | `3` |
| `APP_CONCURRENCY_LOCKTIMEOUTMS` | Row-lock wait limit in ms (PostgreSQL), 0 disables | `5000` |
| `BOOTSTRAP_ADMIN_NAME/EMAIL/PASSWORD` | Creates the first `SYSTEM_ADMIN` if none exists | unset |

Scheduling rules (slot size, duration limits, advance window, priority weights, override policy) live under
`app.scheduling` in `application.yml`.

## Security notes

- Passwords are stored as BCrypt hashes (delegating encoder, `{bcrypt}` prefix) and never returned.
- Tokens carry only the user id. Role and active status are loaded from the database on every request, so a
  deactivated account or a role change takes effect immediately. There is no logout or revocation list: a token
  stays valid until it expires unless the account is deactivated.
- User id and role always come from the authenticated principal, never from request bodies.
- A non-owner asking for someone else's booking gets 404, so booking ids cannot be probed.
- Login failures are indistinguishable (unknown email, wrong password, disabled account).
- **`FACULTY_STAFF` self-registration is not verified.** Anyone can register as faculty and obtain that
  category's higher priority weight. If that matters, restrict `Role.isSelfRegistrable()` to `STUDENT`.
- No real secrets are committed. The dev profile contains an obviously non-production JWT secret.

## Known limitations

- Everything was written without being compiled or executed; the integration tests need Docker.
- Changing a facility (hours, capacity, sport, deactivation) or scheduling maintenance does **not** cancel or move
  existing bookings. The API reports the affected bookings so an administrator can act.
- Nothing marks past `CONFIRMED` bookings as `COMPLETED` automatically; only the dataset importer sets
  `COMPLETED` and `NO_SHOW`.
- Alternatives, availability and batch plans are advisory and lock nothing; the booking workflow re-checks under lock.
- Operation metrics in `/admin/performance` cover the current instance since startup only.
- The dataset importer drops payment, weather, price and rating columns (no matching fields) and skips records
  ending at or after midnight.
- Bookings cannot cross midnight, and facilities cannot be open past 23:59:59.

## Documentation

- [docs/SETUP.md](docs/SETUP.md): the ordered build, configure, migrate, start, import, test and benchmark checklist
- [docs/API.md](docs/API.md): endpoints, roles, request bodies and error codes