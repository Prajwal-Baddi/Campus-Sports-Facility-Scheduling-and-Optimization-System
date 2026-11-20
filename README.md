# Campus Sports Facility Scheduling and Optimization System

A campus-focused sports facility booking application designed to coordinate shared facilities, prevent overlapping reservations, and support reliable scheduling decisions. The project combines **Operating Systems**, **Database Management Systems**, **Design and Analysis of Algorithms**, and **Web Technologies** within a layered application.

> **Project status:** This README describes the project's architecture and intended functionality. The PostgreSQL core schema and Spring Boot development setup are established; features such as a dedicated persistent waitlist and automatic waitlist promotion should be marked complete only after their implementation and tests are verified.

## 1. Problem Statement

Students, faculty, and institutional administrators share limited sports facilities. Competing booking requests, overlapping time slots, scheduled maintenance, and different institutional priorities make manual or basic reservation workflows difficult to manage. The system aims to make bookings more consistent, help users identify feasible alternatives, and improve the use of shared campus resources.

## 2. Objectives

- Provide a centralized interface for viewing facilities and requesting bookings.
- Prevent overlapping confirmed bookings, including during simultaneous requests.
- Respect operating hours, facility capacity, and maintenance restrictions.
- Apply institution-defined allocation priorities when evaluating eligible competing requests.
- Suggest feasible alternative slots or facilities when requested options are unavailable.
- Preserve booking status, cancellation history, and auditable administrative activity.
- Support waitlist-based reallocation as an extension to basic booking workflows.

## 3. Technology Stack

| Layer | Technology | Purpose |
| --- | --- | --- |
| Frontend | React | User-facing interfaces for students, faculty/staff, and administrators |
| Backend | Java 21, Spring Boot 3.5.x | REST APIs and application services |
| Security | Spring Security | Authentication and role-based authorization |
| Persistence | Spring Data JPA / Hibernate | Repository and entity mapping |
| Database | PostgreSQL | Relational storage and transaction-scoped locking |
| Schema migrations | Flyway | Versioned database evolution |
| Build | Maven | Dependencies, compilation, and testing |
| Test database | H2 (PostgreSQL mode) | Isolated automated tests |

The development environment has used **PostgreSQL 18** locally on Windows 11. Local versions can be adjusted as long as they are compatible with the project configuration.

## 4. System Architecture

The application follows a **layered architecture**. Its four engines are logical modules within the Spring Boot backend, **not separate microservices**.

```mermaid
flowchart TB
    U[Students / Faculty & Staff / Administrators] --> UI[React Web Interface]
    UI --> E1[E1: Web Interaction & Access Control]
    E1 --> E3[E3: Concurrency & Resource Management]
    E3 --> E2[E2: Resource Allocation & Optimization]
    E2 --> E4[E4: Scheduling Data & Transaction Management]
    E4 <--> DB[(PostgreSQL Database)]
    E4 --> E3
    E3 --> E1
    E1 --> UI
```

### Engine responsibilities

| Engine | Responsibilities |
| --- | --- |
| **E1 — Web Interaction & Access Control** | HTTP request handling, authentication, authorization, role-based permissions, input validation, and responses |
| **E2 — Resource Allocation and Optimization** | Booking/maintenance conflict detection, priority rules, feasibility checking, and alternative slot/facility recommendations |
| **E3 — Concurrency and Resource Management** | Coordinate simultaneous requests, acquire database-backed facility locks, and protect critical booking operations |
| **E4 — Scheduling Data and Transaction Management** | Persistence, relational integrity, transactional commit/rollback, indexed queries, and audit records |

**Important boundary:** E3 requests transaction-scoped locks through the application persistence layer; PostgreSQL manages and releases those locks on transaction completion. E2 makes allocation decisions, while E4 persists the outcome.

## 5. Typical Booking Workflow

1. A user selects a sport, facility, date, time interval, and participant count.
2. E1 authenticates the user, checks permissions, and validates the request.
3. E3 coordinates the booking operation and acquires the relevant database-backed facility lock within the transaction.
4. While access is protected, E2 evaluates the requested interval against confirmed bookings, maintenance windows, capacity, and institutional rules, using E4 for database reads.
5. If valid, E4 persists the booking and audit event and commits. If not, the transaction does not create a confirmed booking.
6. PostgreSQL releases the transaction-scoped lock after commit or rollback.
7. The result returns through E3 and E1 to the user interface, with a confirmation or an explanation/alternative options.

### Interval overlap rule

Two half-open intervals `[start, end)` overlap when:

```text
requested_start < existing_end
AND
requested_end > existing_start
```

Thus `16:00–17:00` and `17:00–18:00` do **not** overlap. A final conflict check must happen inside the protected transaction; a preliminary availability lookup alone cannot prevent racing bookings.

## 6. Functional Scope

The project's requirements baseline includes:

- User registration and authentication; role-based access control.
- Facility administration and facility availability checking.
- Booking creation, input validation, and overlapping-booking prevention.
- Prevention of bookings during scheduled maintenance.
- Priority-aware allocation for eligible competing requests.
- Alternative time-slot and capacity-aware facility recommendations.
- Booking cancellation, booking history, and audit tracking.
- Administrative monitoring and reporting.
- **Planned/extension scope:** Persistent waitlist registration and automatic allocation when slots become available.

The functional-requirements portfolio is a **specification/demo of intended behavior**, not proof that every listed capability is deployed or tested.

## 7. Database Design

The core schema supplied in **Flyway migrations V1–V5** contains five application tables:

| Table | Purpose |
| --- | --- |
| `users` | Accounts, authentication-related data, and application roles |
| `facilities` | Sports facility metadata, capacity, operating hours, and active status |
| `bookings` | Facility requests, booking intervals, status, category, and priority information |
| `maintenance_periods` | Time intervals when a facility cannot be booked |
| `audit_logs` | Actor, action, entity reference, reason, and occurrence time |

### Relationships

- `bookings.user_id` → `users.id` (**many bookings to one user**)
- `bookings.facility_id` → `facilities.id` (**many bookings to one facility**)
- `maintenance_periods.facility_id` → `facilities.id` (**many maintenance periods to one facility**)
- `audit_logs.actor_id` → `users.id` (**optional actor reference**)

### Migrations

```text
src/main/resources/db/migration/
├── V1__create_core_schema.sql
├── V2__create_indexes.sql
├── V3__seed_reference_data.sql
├── V4__add_maintenance_audit_action.sql
└── V5__add_historical_booking_statuses.sql
```

The database uses indexes to support availability, booking history, maintenance checks, and audit queries. The unique confirmed-slot constraint prevents duplicate confirmed **start times** per facility/date; by itself it does **not** rule out all partially overlapping time intervals. Application conflict checking plus the concurrency protocol are therefore required.

> **Waitlist note:** The V1–V5 schema does not define a `waitlist` table or a `priority_requests` table. If those features are implemented, document their later migrations and corresponding tests here. Booking priorities are already represented in the core `bookings` table through `priority_weight` and `policy_reference`.

## 8. Development Setup

### Prerequisites

- Java Development Kit **21**
- Maven **3.9+**
- PostgreSQL (local database)
- Node.js and npm (for the React frontend, if present in the repository)
- Git

### Clone the repository

```bash
git clone <YOUR_REPOSITORY_URL>
cd <YOUR_PROJECT_DIRECTORY>
```

Replace the placeholders with the published repository URL and directory name.

### Configure PostgreSQL

Create a development database (the project has used `campus_scheduling`) and a role with the permissions required to run its application and migrations.

Example in `psql`, executed using an appropriately privileged account:

```sql
CREATE DATABASE campus_scheduling;
CREATE ROLE campus_dev LOGIN PASSWORD 'replace-with-a-local-password';
```

**Permissions:** Grant access according to your Flyway ownership/migration policy. Migration execution may require schema creation or ownership privileges; ordinary CRUD grants alone may not be sufficient. Avoid committing real database passwords.

### Configure application settings

The project has used the `dev` profile with `application-dev.yml` for local PostgreSQL configuration. Supply credentials through environment variables or a private local configuration file. For example, in **PowerShell**:

```powershell
$env:SPRING_PROFILES_ACTIVE = "dev"
$env:DB_URL = "jdbc:postgresql://localhost:5432/campus_scheduling"
# Configure the database username, password, and JWT secret
# using the exact property names defined in application-dev.yml.
```

Do **not** assume a particular environment-variable name for credentials without checking the configuration file. Never commit actual passwords or signing secrets.

### Build and run the backend

From the directory containing `pom.xml`:

```powershell
mvn clean compile
mvn spring-boot:run
```

The backend has previously been run with the `dev` profile on **port 8080**. On startup, Flyway validates/applies migrations as configured.

### Run tests

```powershell
mvn test
```

The test profile has used an in-memory H2 database. Verify that the active test profile and fixture data match your repository setup.

### Run the frontend (if included)

From the directory containing the React application's `package.json`:

```bash
npm install
npm run dev
```

Check the frontend's actual npm scripts and API base URL; the command above assumes a Vite-style React setup.

## 9. Example Verification Cases

| Test case | Expected result |
| --- | --- |
| A valid booking for a free slot | Booking can be confirmed after all constraints pass |
| Two simultaneous overlapping requests for one facility | No more than one conflicting confirmed booking |
| Request overlapping maintenance | Booking cannot be confirmed for the unavailable interval |
| Adjacent bookings, e.g. 16:00–17:00 and 17:00–18:00 | Both can be valid if other constraints pass |
| Unauthorized user attempts an administrator action | Request is denied |
| Failure during booking persistence | No partially committed booking changes |
| Cancellation | Booking history retained; released slot becomes available for evaluation |
| Alternative-slot search | Suggestions satisfy duration, facility, and maintenance constraints |

**Performance tests should report actual measured values**, the hardware/test environment, dataset size, load and pass/fail criteria rather than presenting targets as results. The current working dataset has been described as approximately **1.3K records**, not 100K.

## 10. Project Organization

The following is a **conceptual structure**. Adjust paths to reflect the actual repository before publishing:

```text
project-root/
├── pom.xml
├── src/
│   ├── main/
│   │   ├── java/com/campus/scheduling/   # Backend application packages
│   │   └── resources/
│   │       ├── application-dev.yml
│   │       └── db/migration/               # Flyway SQL files
│   └── test/                               # Automated tests
├── frontend/                               # React app, if colocated
├── docs/                                   # Diagrams, portfolio, evidence
└── README.md
```

## 11. Academic Foundations

| Course | Applied concepts |
| --- | --- |
| **Operating Systems** | Concurrency, synchronization, mutual exclusion, critical sections, deadlock/failure handling |
| **Design and Analysis of Algorithms** | Interval overlap checks, sorted interval scans, priority ranking, greedy facility recommendations |
| **Database Management Systems** | ER modelling, foreign keys, indexes, ACID transactions, integrity constraints, auditing |
| **Web Technologies** | React interfaces, REST architecture, request validation, authentication, role-based access |

## 12. Future Improvements

- Complete and test persistent waitlist management and automatic promotion if not yet implemented.
- Add calendar integration and user notifications where required.
- Benchmark response times and concurrency behaviour on the actual dataset.
- Improve allocation and utilization reporting using measured usage patterns.
- Add deployment documentation, automated CI checks, and end-to-end tests.

## 13. Documentation

Include links to the following once added to the repository:

- System architecture and engine interaction diagrams
- Database ER diagram and Flyway migrations
- Functional and non-functional requirements
- Test evidence (API, SQL, concurrency, and performance)
- Interactive requirements portfolio

