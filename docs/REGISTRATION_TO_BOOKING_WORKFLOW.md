# Registration to booking request workflow

Campus Sports Facility Scheduling and Optimization System  
Implementation reference as of 24 November 2026

A new user registers, logs in to obtain a JWT, selects a facility and time, and submits a booking. The backend authenticates the user, validates the request, locks the facility, checks the current schedule, and commits a confirmed booking together with an audit event. Registration itself does not book a slot or issue a JWT.

This guide follows the Java implementation in this repository. It is intended for developers tracing requests and users testing with Swagger. Examples are illustrative; they are not records created in your database. The source index links every filename mentioned below to its actual location.

## 1 System boundaries

The four engines are packages in one Spring Boot application, rather than separate network services.

| Engine | Package under com.campus.scheduling | Responsibility |
| --- | --- | --- |
| E1 Web technologies | `engine.wt` | Controllers, request validation, authentication and response mapping |
| E2 Algorithms | `engine.daa` | Scheduling rules, allocation decisions, category eligibility and suggestions |
| E3 Operating systems | `engine.os` | Workflow coordination, transactions, locking and retries |
| E4 Database management | `engine.dbms` | Entities, repositories, persistence and auditing |

Shared configuration is in `config`; validation, enums, responses and exceptions are in `common`.

```mermaid
flowchart TD
    A[User in Swagger or another API client] --> B[Register]
    B --> C[Login]
    C --> D[Receive JWT and authorize client]
    D --> E[Browse facilities and availability]
    E --> F[Submit booking]
    F --> G[Authenticate and validate]
    G --> H[Start transaction and lock facility]
    H --> I[Read current maintenance and bookings]
    I --> J{Allocation permitted}
    J -->|Yes| K[Save confirmed booking and audit event]
    K --> L[Commit and release lock]
    L --> M[Return HTTP 201 with booking details]
    J -->|No| N[Return rejection without creating booking]
    N --> O[Optionally request alternatives]
    O --> E
```

## 2 Requests the user sends

Default local base URL: `http://localhost:8080`. Swagger UI: `http://localhost:8080/swagger-ui/index.html`. Replace the port if configured differently.

| Order | Request | Authentication | Successful result |
| --- | --- | --- | --- |
| 1 | `POST /api/v1/auth/register` | Public | 201 with account summary |
| 2 | `POST /api/v1/auth/login` | Public | 200 with JWT and account summary |
| 3 | `GET /api/v1/facilities` | Bearer JWT | 200 with paged facilities |
| 4 | `GET /api/v1/facilities/{id}` | Bearer JWT | 200 with facility details |
| 5 | `GET /api/v1/facilities/availability?date=2026-11-25&facilityId=3` | Bearer JWT | 200 with free windows |
| 6 | `POST /api/v1/bookings` | Bearer JWT | 201 with confirmed booking |
| 7 | `GET /api/v1/bookings/my` or `GET /api/v1/bookings/{id}` | Bearer JWT | 200 with authorized booking information |
| Optional | `POST /api/v1/scheduling/alternatives` | Bearer JWT | 200 with an advisory decision and suggestions |

Browsing and availability help the user choose; the booking endpoint does not require these calls to have occurred first.

## 3 Shared HTTP processing

`SecurityConfig.java` configures public routes, authenticated routes, role restrictions, CORS and stateless sessions. It installs `JwtAuthenticationFilter.java` before Spring Security's username/password authentication filter position.

For a protected request, the JWT filter extracts `Authorization: Bearer <token>`, calls `JwtService.parseUserId()`, and loads the current account through `UserDataService.getById()` and `UserRepository.java`. It verifies the token signature, issuer and expiry; the account must still exist and be active. `AuthenticatedUser.forRequest()` supplies the stored role and ID to the security context. Permissions therefore reflect the current database account, rather than client supplied role fields.

Spring Security checks route access. Spring MVC then selects the controller, Jackson converts JSON to the request DTO, and Jakarta Bean Validation checks `@Valid` bodies. The controller receives the principal through `@AuthenticationPrincipal`.

```text
HTTP client
  -> SecurityConfig.java and Spring Security filter chain
  -> JwtAuthenticationFilter.java
       -> JwtService.java
       -> UserDataService.java -> UserRepository.java -> User.java / users
  -> Spring MVC routing and JSON conversion
  -> Request DTO validation
  -> Controller -> application services
  -> Response DTO -> ApiResponse.java -> JSON response
```

Registration and login are public and need no JWT, although they still pass through the filter chain. The JWT filter does not perform password login.

## 4 Register an account

### Sample request

Execute `POST /api/v1/auth/register` with `Content-Type: application/json`:

```json
{
  "name": "Aarav Sharma",
  "email": "aarav.sharma@example.com",
  "password": "CampusPlay2026!",
  "role": "STUDENT"
}
```

The password is a demonstration value. Omitted role defaults to `STUDENT`; only `STUDENT` and `FACULTY_STAFF` are self registrable.

### Ordered file and method flow

1. **`SecurityConfig.java`** permits public registration.
2. **`AuthController.register()` in `AuthController.java`** receives `@Valid @RequestBody RegisterRequest`.
3. **`RegisterRequest.java`** requires a nonblank name up to 100 characters, a nonblank valid email up to 255 characters, and a nonblank strong password. **`StrongPassword.java`** delegates to **`StrongPasswordValidator.java`**, which requires at least 10 characters, a letter, a digit and at most 72 UTF-8 bytes.
4. **`AuthService.register()` in `AuthService.java`** supplies the default role and checks **`Role.java`**. Administrative self registration is rejected with HTTP 403.
5. The encoder configured in **`SecurityConfig.passwordEncoder()`** creates a BCrypt hash with an algorithm prefix. Hashing happens before the transaction so it is not repeated on a database retry.
6. **`TransactionalExecutor.execute("auth.register", ...)` in `TransactionalExecutor.java`** begins the database work.
7. **`UserDataService.create()` in `UserDataService.java`** trims the name, normalizes the email through **`User.normalizeEmail()` in `User.java`**, checks **`UserRepository.existsByEmail()`**, and persists with `saveAndFlush()`. Email normalization trims and lowercases the value. The unique email constraint also protects against simultaneous duplicate registrations.
8. **`User.java`** maps the new account to `users`. It starts active with `emailVerified=false`.
9. **`AuditService.record()` in `AuditService.java`** persists `USER_REGISTERED` through **`AuditLogRepository.java`** and **`AuditLog.java`**, including the role in metadata. User and audit writes share the transaction.
10. **`UserResponse.from()` in `UserResponse.java`** creates a public summary. After the executor commits, the controller wraps it in **`ApiResponse.ok()` in `ApiResponse.java`** and returns **201 Created**.

```mermaid
sequenceDiagram
    actor U as User
    participant C as AuthController.java
    participant S as AuthService.java
    participant T as TransactionalExecutor.java
    participant D as UserDataService.java
    participant A as AuditService.java
    participant DB as PostgreSQL
    U->>C: POST register with valid RegisterRequest
    C->>S: register(request)
    S->>S: Check role and hash password
    S->>T: execute auth.register
    T->>DB: Begin transaction
    T->>D: create account
    D->>DB: UserRepository checks email and inserts user
    T->>A: record USER_REGISTERED
    A->>DB: AuditLogRepository saves audit entry
    T->>DB: Commit
    T-->>S: UserResponse
    S-->>C: UserResponse
    C-->>U: 201 with ApiResponse
```

The response includes `id`, `name`, `email`, `role`, `active` and `createdAt` under `data`. Neither password nor hash is included. If account or audit persistence fails, the transaction rolls back. A duplicate email returns HTTP 409. A successful registration does not return a JWT; login is separate.

### Current email verification integration

`EmailVerificationService.java`, `VerificationTokenService.java`, `VerificationEmailSender.java`, `EmailVerificationToken.java` and `EmailVerificationTokenRepository.java` provide verification components. Issuance stores a token hash with a 15 minute expiry. Confirmation checks expiry, consumption, active account and email binding, then verifies the email and consumes the token atomically.

However, `AuthService.register()` calls neither token issuance nor email delivery. `AuthController.java` exposes only registration and login. `AuthenticatedUser.java`, `JwtAuthenticationFilter.java` and the booking account check do not enforce `emailVerified`. The implemented HTTP journey therefore proceeds directly from registration to login; email confirmation is not currently a required step. SMTP settings alone do not connect these components to registration.

## 5 Login and obtain a JWT

Execute `POST /api/v1/auth/login`:

```json
{
  "email": "aarav.sharma@example.com",
  "password": "CampusPlay2026!"
}
```

1. **`SecurityConfig.java`** permits the public route.
2. **`AuthController.login()`** binds and validates **`LoginRequest.java`**. Both fields must be nonblank; email is limited to 255 characters and password to 128 characters.
3. **`AuthService.login()`** additionally rejects passwords exceeding 72 UTF-8 bytes. It calls Spring Security's **`AuthenticationManager.authenticate()`** with the email and password.
4. Spring Security's authentication provider calls **`DatabaseUserDetailsService.loadUserByUsername()` in `DatabaseUserDetailsService.java`**, which uses **`UserDataService.findByEmail()`** and **`UserRepository.java`** to find the normalized email.
5. **`AuthenticatedUser.forLogin()` in `AuthenticatedUser.java`** supplies the hash and active status. Spring Security checks the password with the configured encoder and checks account eligibility.
6. `AuthService` translates unknown email, wrong password and disabled account authentication failures to **`InvalidCredentialsException.java`**, resulting in HTTP 401 with a generic credentials error.
7. On success, `AuthService` reloads the user and calls **`JwtService.issue(userId)` in `JwtService.java`**. The HS256 signed JWT contains a unique ID, issuer, user ID subject, issue time and expiry. Configured lifetime defaults to 60 minutes.
8. **`AuthResponse.bearer()` in `AuthResponse.java`** returns `token`, `tokenType`, `expiresAt` and `user`. The controller wraps it in `ApiResponse` and returns **HTTP 200**.

```text
AuthController.java login -> LoginRequest.java validation
  -> AuthService.java login
  -> AuthenticationManager and Spring Security authentication provider
  -> DatabaseUserDetailsService.java loadUserByUsername
  -> UserDataService.java findByEmail -> UserRepository.java -> users
  -> PasswordEncoder comparison and active account check
  -> JwtService.java issue
  -> AuthResponse.java + UserResponse.java -> ApiResponse.java -> HTTP 200
```

In Swagger, copy **`data.token`**, click **Authorize**, paste only the token and authorize. The bearer scheme configured by `OpenApiConfig.java` adds the header prefix. Other clients must send:

```http
Authorization: Bearer <token from data.token>
```

Protected calls present the JWT each time. These endpoints do not issue a refresh token; log in again when the JWT expires.

## 6 Select a facility and inspect availability

### Browse facilities

Send `GET /api/v1/facilities?sportType=BADMINTON&minCapacity=4`, then `GET /api/v1/facilities/{id}` for a chosen facility. Use a returned ID rather than assuming an ID assignment.

```text
JWT authentication
  -> FacilityController.java list or get
  -> PageRequestFactory.java for list paging and allowed sorting
  -> FacilityQueryService.java
  -> FacilityDataService.java -> FacilityRepository.java -> Facility.java / facilities
  -> FacilityResponse.java -> PageResponse.java for lists -> ApiResponse.java
```

`FacilityController.list()` restricts ordinary users to active facilities. `FacilityQueryService.get()` returns 404 for an inactive facility requested by a non-admin. Inspect capacity and operating hours before choosing a slot.

### Read free windows

Assuming the selected facility has ID 3:

```http
GET /api/v1/facilities/availability?date=2026-11-25&facilityId=3
Authorization: Bearer <token>
```

1. **`FacilityController.availability()`** parses the date and filters, obtains the principal, and prepares paging.
2. **`FacilityQueryService.availability()`** rejects a past date or a date beyond the advance window and checks facility visibility.
3. **`FacilityDataService.java`** loads facilities. **`BookingDataService.findActiveSlotsForFacilities()`** reads blocking bookings through **`BookingRepository.java`** and **`BookingSlot.java`**. **`MaintenanceDataService.findByFacilitiesOnDate()`** reads maintenance through **`MaintenancePeriodRepository.java`**.
4. **`BlockedIntervals.java`** combines occupied and maintenance intervals. For today the query service also excludes elapsed time up to the next slot boundary.
5. **`FreeWindowCalculator.freeWindows()` in `FreeWindowCalculator.java`** subtracts blocked intervals from operating hours.
6. **`FacilityAvailability.java`** and **`TimeWindowResponse.java`** carry the results in a paged `ApiResponse` with HTTP 200.

Availability does not reserve a slot or replace all booking checks. Another user can take an interval before the booking request arrives. Participant count and category rules are checked during booking.

## 7 Submit a booking

### Sample booking request

Assume facility 3 is an active badminton court with capacity for four, open for the requested hour, without overlapping maintenance or bookings. Replace the ID with the one returned in your environment. The example date is tomorrow relative to 24 November 2026; change it when testing later.

```http
POST /api/v1/bookings
Authorization: Bearer <token>
Content-Type: application/json
```

```json
{
  "facilityId": 3,
  "date": "2026-11-25",
  "startTime": "10:00:00",
  "endTime": "11:00:00",
  "participantCount": 4,
  "category": "STUDENT",
  "purpose": "Badminton practice",
  "overrideRequested": false
}
```

The body contains no user ID, role, status or priority weight. The backend obtains identity from authentication and calculates the outcome. The request field is `date`; the response field is `bookingDate`.

### Request validation and controller adaptation

**`CreateBookingRequest.java`** requires a positive facility ID, date, both times, participant count from 1 to 10000 and category. Purpose is optional with a 255 character limit. Override reason is optional with a 500 character limit. **`StartBeforeEnd.java`** and **`StartBeforeEndValidator.java`** require the start before the end. Missing times or reversed times cause HTTP 400 before the workflow is invoked.

**`BookingController.create()` in `BookingController.java`** constructs **`SchedulingRequest.java`** using the principal's ID and role plus the validated body. An omitted or null `overrideRequested` becomes false. It calls **`BookingWorkflowService.createBooking()`** directly. Ordinary booking creation does not pass through `SchedulingController.java` or the advisory `SchedulingService.java` facade.

### Scheduling checks before the transaction

`BookingWorkflowService.createBooking()` calls **`RequestValidator.requireValid()` in `RequestValidator.java`** and receives **`RequestAnalysis.java`**, including a **`TimeInterval.java`**. Malformed data produces HTTP 400; well formed data breaking scheduling rules produces HTTP 422.

| Rule | Checked-in configuration or behavior |
| --- | --- |
| Alignment | Start and end on 30 minute boundaries, with zero seconds and nanoseconds |
| Minimum duration | 30 minutes |
| Maximum duration | 180 minutes |
| Advance window | At most 30 days from the application's current date |
| Past start | Rejected |
| Overnight booking | Not supported by this request shape; start must precede end on the same date |

**`PriorityPolicy.requireCategoryAllowed()` in `PriorityPolicy.java`** checks the authenticated role against the category. Students may use `STUDENT` or `OTHERS`. Faculty/staff may also use `FACULTY_STAFF`. Administrators may use all categories, including `INSTITUTIONAL_EVENT`. An ineligible category returns HTTP 403.

**`ClockConfig.java`** supplies the clock. **`SchedulingProperties.java`** uses `app.scheduling.time-zone` when provided and otherwise the server's default zone. Date/time fields represent campus wall-clock values; configure the campus zone consistently. Audit and response timestamps represent instants and can appear in UTC.

### Protected transaction and allocation

1. **`TransactionalExecutor.execute("booking.create", ...)`** starts an attempt at `READ_COMMITTED` isolation and applies the database lock timeout through **`LockTimeoutApplier.java`**.
2. **`BookingWorkflowService.attemptCreate()`** calls `requireCurrentUser()`. **`UserDataService.java`** reloads the account. It must be active, and its role must still match the request principal. Failure returns HTTP 403.
3. **`BookingLockService.lockFacility()` in `BookingLockService.java`** registers lock ordering through **`TransactionLockRegistry.java`**, then calls **`FacilityDataService.lockById()`**.
4. **`FacilityRepository.findByIdForUpdate()` in `FacilityRepository.java`** uses `PESSIMISTIC_WRITE` to lock the facility row. An unknown ID returns HTTP 404. The facility row serializes cooperating booking changes, including requests for different dates on the same facility.
5. **`BookingConsistencyChecker.inspect()` in `BookingConsistencyChecker.java`** requires proof of the facility lock. It checks active status and opening hours, then overlapping maintenance through **`MaintenanceDataService.java`** and **`MaintenancePeriodRepository.java`**. If those checks permit it, it reads blocking bookings through **`BookingDataService.findConflicts()`** and **`BookingRepository.findConflicting()`**.
6. **`SlotInspection.java`** carries the state to **`AllocationDecider.decide()` in `AllocationDecider.java`**. It checks category eligibility, capacity through **`FacilityCompatibilityChecker.java`**, active status, opening hours, maintenance and conflicts. A free eligible slot is allocated. A contested slot needs an explicitly requested and permitted override.
7. **`AllocationDecision.java`** represents the outcome. A rejection returns from the attempt without creating a booking. After the executor finishes, **`AllocationRejections.toException()` in `AllocationRejections.java`** maps the decision to an HTTP-level exception. A rejected override decision can be audited independently; an ordinary conflict is not audited.
8. For normal success, **`Booking.java`** constructs a new `CONFIRMED` booking with the authenticated user, facility, times, category, calculated weight, policy reference and purpose.
9. **`BookingDataService.save()`** calls **`BookingRepository.saveAndFlush()`**, writing to `bookings` and checking constraints inside the attempt. A known active-slot constraint failure becomes a booking conflict.
10. **`BookingWorkflowService.writeCreateAudit()`** invokes **`AuditService.record()`**, writing `BOOKING_CREATED` through **`AuditLogRepository.java`**. Metadata includes facility, date, times, category, priority weight, policy reference and outcome.
11. **`BookingView.from()` in `BookingView.java`** creates a detached view inside the transaction. **`BookingWorkflowResult.java`** carries it and the displaced booking IDs, empty for an ordinary booking.
12. **`TransactionalExecutor.java`** commits. PostgreSQL releases the facility lock on transaction completion. An exception during the write attempt rolls back its changes and releases its locks.

With the example category and checked-in weights, `priorityWeight=10` and `policyReference=CATEGORY_WEIGHTS:STUDENT`.

### Booking sequence diagram

```mermaid
sequenceDiagram
    actor U as User
    participant F as JwtAuthenticationFilter.java
    participant C as BookingController.java
    participant W as BookingWorkflowService.java
    participant T as TransactionalExecutor.java
    participant L as BookingLockService.java
    participant I as BookingConsistencyChecker.java
    participant D as AllocationDecider.java
    participant B as BookingDataService.java
    participant A as AuditService.java
    participant DB as PostgreSQL
    U->>F: POST booking with JWT and JSON
    F->>F: Verify JWT and reload current account
    F->>C: Authenticated request
    C->>C: Validate CreateBookingRequest and build SchedulingRequest
    C->>W: createBooking(request)
    W->>W: RequestValidator and PriorityPolicy checks
    W->>T: execute booking.create
    T->>DB: Begin READ_COMMITTED transaction
    T->>W: attemptCreate
    W->>W: Reload and check account
    W->>L: lockFacility(facilityId)
    L->>DB: FacilityRepository row lock via FacilityDataService
    W->>I: inspect current slot under lock
    I->>DB: Read maintenance and blocking bookings
    I-->>W: SlotInspection
    W->>D: decide(request, facility, inspection)
    D-->>W: AllocationDecision
    alt Eligible free slot
        W->>B: Save confirmed booking
        B->>DB: BookingRepository saveAndFlush
        W->>A: record BOOKING_CREATED
        A->>DB: AuditLogRepository save
        W-->>T: BookingWorkflowResult
        T->>DB: Commit and release lock
        T-->>W: Committed result
        W-->>C: BookingWorkflowResult
        C-->>U: HTTP 201 with booking and Location header
    else Allocation rejected
        W-->>T: Rejection without booking writes
        T->>DB: End transaction and release lock
        T-->>W: Rejected attempt
        W->>W: Map rejection to exception
        W-->>U: Error through GlobalExceptionHandler
    end
```

Repository calls are abbreviated behind services. The executor runs the attempt synchronously; it is not a separate worker process.

### Response path

```text
Booking.java entity
  -> BookingView.java -> BookingWorkflowResult.java
  -> transaction commit
  -> BookingController.java
  -> CreateBookingResponse.java -> BookingResponse.java
  -> ApiResponse.java -> Jackson JSON serialization
  -> HTTP 201 Created
```

The controller sets `Location: /api/v1/bookings/{createdId}`. An illustrative success response is:

```json
{
  "success": true,
  "data": {
    "booking": {
      "id": 125,
      "userId": 42,
      "facilityId": 3,
      "facilityName": "Badminton Court 1",
      "bookingDate": "2026-11-25",
      "startTime": "10:00:00",
      "endTime": "11:00:00",
      "participantCount": 4,
      "category": "STUDENT",
      "status": "CONFIRMED",
      "priorityWeight": 10,
      "policyReference": "CATEGORY_WEIGHTS:STUDENT",
      "purpose": "Badminton practice",
      "createdAt": "2026-11-24T05:30:00Z",
      "updatedAt": "2026-11-24T05:30:00Z"
    },
    "displacedBookingIds": []
  },
  "timestamp": "2026-11-24T05:30:00Z"
}
```

IDs, names and timestamps above are examples. Time strings may appear without seconds, such as `10:00`, depending on serialization formatting. `ApiResponse.ok()` sets `error=null`; configured non-null JSON inclusion omits it. A null `statusReason` is omitted too.

## 8 Concurrency and overlap protection

Suppose two users request overlapping times at the same facility. The first transaction locks the facility, reads its schedule, saves a booking and commits. The second waits for the same facility lock. When it obtains the lock, its conflict read at `READ_COMMITTED` sees the first committed booking and rejects an ordinary overlapping request.

The repository overlap predicate is:

```text
existing.startTime < requested.endTime
AND existing.endTime > requested.startTime
```

Only blocking statuses, currently `CONFIRMED`, occupy slots. Half-open intervals allow adjacent bookings: `10:00 to 11:00` and `11:00 to 12:00` do not conflict. Cancelled and displaced bookings remain in history without occupying a confirmed slot.

The unique active-slot constraint prevents duplicate confirmed start times per facility and date. It does not detect all partial overlaps. The facility lock plus the conflict read under that lock supply the wider overlap protection for cooperating workflows. Entity version fields provide an additional concurrency check.

**`TransientFailureClassifier.java`**, **`RetryPolicy.java`**, **`ConcurrencyProperties.java`** and `TransactionalExecutor.java` control retries. Each attempt gets a fresh transaction and rereads state. Checked-in defaults are three maximum attempts, initial 50 ms backoff, multiplier 2 and a 500 ms cap. Validation errors, ordinary booking conflicts and non-transient constraint violations are not retried. Exhausted lock failures produce HTTP 503; exhausted version conflicts produce HTTP 409.

## 9 Rejections and error flow

**`GlobalExceptionHandler.java`** translates controller and service exceptions into **`ApiError.java`** and **`ApiResponse.java`**, using **`ErrorCode.java`**. Security-chain authentication and authorization failures use **`RestAuthenticationEntryPoint.java`** and **`RestAccessDeniedHandler.java`**.

| Condition | HTTP status | Decision point |
| --- | --- | --- |
| Missing start or end | 400 | `CreateBookingRequest.java` validation |
| Invalid JSON, time format or enum | 400 | JSON conversion and `GlobalExceptionHandler.java` |
| End not after start | 400 | `StartBeforeEndValidator.java` or `RequestValidator.java` |
| Weak registration password | 400 | `StrongPasswordValidator.java` |
| Missing, expired or invalid JWT | 401 | JWT filter and authentication entry point |
| Wrong credentials or disabled login account | 401 | `AuthService.java` and Spring Security |
| Admin role requested during registration | 403 | `AuthService.java` and `Role.java` |
| Ineligible booking category | 403 | `PriorityPolicy.java` |
| Account change detected in booking attempt | 403 | `BookingWorkflowService.requireCurrentUser()` |
| Unknown facility | 404 | `FacilityDataService.java` |
| Non-owner reads another user's booking | 404 | `BookingQueryService.java` |
| Duplicate email | 409 | `UserDataService.java` and database uniqueness |
| Occupied requested slot | 409 | `AllocationDecider.java` and `AllocationRejections.java` |
| Past time, wrong alignment or duration | 422 | `RequestValidator.java` |
| Capacity exceeded, closed, inactive or under maintenance | 422 | `AllocationDecider.java` and `AllocationRejections.java` |
| Lock contention after allowed attempts | 503 | `TransactionalExecutor.java` |
| Unexpected server failure | 500 | `GlobalExceptionHandler.java` fallback |

For an authenticated request with both times missing, a representative response is:

```json
{
  "success": false,
  "error": {
    "code": "VALIDATION_ERROR",
    "message": "The request contains invalid data.",
    "path": "/api/v1/bookings",
    "violations": [
      { "field": "startTime", "message": "must not be null" },
      { "field": "endTime", "message": "must not be null" }
    ]
  },
  "timestamp": "2026-11-24T05:30:00Z"
}
```

Message wording and violation order can vary. Authentication failure can return 401 before body validation. A validation failure creates no booking.

An allocation rejection returns a decision inside the attempt, allowing that transaction to finish without business writes. A write failure instead throws and rolls back changes. A rejected override decision can create `BOOKING_REJECTED` through `AuditService.recordIndependently()` in its own transaction; this audit is independent of booking success. Ordinary conflict rejections do not write audit rows.

## 10 Alternatives and priority overrides

### Request alternatives after a conflict

A booking conflict does not automatically return alternative slots. Send a separate authenticated `POST /api/v1/scheduling/alternatives`:

```json
{
  "facilityId": 3,
  "date": "2026-11-25",
  "startTime": "10:00:00",
  "endTime": "11:00:00",
  "participantCount": 4,
  "category": "STUDENT",
  "overrideRequested": false
}
```

```text
SchedulingController.java alternatives
  -> AlternativesRequest.java validation
  -> SchedulingApiService.java alternatives
  -> SchedulingRequest.java
  -> SchedulingService.java suggestAlternatives
  -> AlternativesService.java findAlternatives
       -> RequestValidator.java and PriorityPolicy.java
       -> FacilityDataService.java
       -> AdvisoryInspector.java
       -> AllocationDecider.java
       -> BookingDataService.java and MaintenanceDataService.java
       -> FacilityCompatibilityChecker.java
       -> BlockedIntervals.java
       -> AlternativeSlotGenerator.java
       -> AllocationRanker.java
  -> AlternativesResult.java -> ApiResponse.java -> HTTP 200
```

The service considers the original facility and compatible active facilities of the same sport with enough capacity. It generates and ranks feasible intervals on the chosen date. Defaults limit results to five, the time search radius to 180 minutes around the requested start, and other facilities examined to three. `AdvisoryInspector.java` reads without the booking lock. Suggestions and batch optimization do not persist bookings. Submit a new booking using a selected suggestion; the protected write flow checks it again.

### Administrative override branch

Ordinary student requests use `overrideRequested=false`. Priority weight does not automatically evict existing bookings. For an occupied slot with override requested, **`PriorityPolicy.checkOverride()`** requires an enabled policy, an allowed administrator role, sufficient written justification, strictly higher weight than every displaced booking, a permitted number of victims and sufficient notice.

Checked-in defaults require at least 20 reason characters, at most three displaced bookings and 120 minutes of notice before affected bookings. Weights are `STUDENT=10`, `FACULTY_STAFF=20`, `INSTITUTIONAL_EVENT=30`, `OTHERS=5`.

On approval, `BookingWorkflowService.java` marks victims `DISPLACED`, saves the new confirmed booking, and records `BOOKING_CREATED`, `PRIORITY_OVERRIDE` and one `BOOKING_DISPLACED` event per victim in the same transaction. The response lists displaced IDs. Hard restrictions such as maintenance and capacity remain rejection reasons. Override policy checks apply to contested slots; an eligible free slot uses normal allocation.

## 11 Retrieve or change the booking

Use `GET /api/v1/bookings/my` for personal history, or `GET /api/v1/bookings/{id}` with the created ID.

```text
JWT authentication
  -> BookingController.java mine or get
  -> BookingQueryService.java
  -> BookingDataService.java
  -> BookingRepository.java
  -> Booking.java / bookings with user and facility data
  -> BookingResponse.java
  -> PageResponse.java for lists -> ApiResponse.java -> HTTP 200
```

History takes its user filter from the principal. Detail lookup permits the owner or an administrator; a different ordinary user receives 404. `GET /api/v1/bookings` without `/my` is an administrative search restricted by `SecurityConfig.java`.

Cancellation uses `PATCH /api/v1/bookings/{id}/cancel`; rescheduling uses `PATCH /api/v1/bookings/{id}/reschedule`. They pass through `BookingController.java` to `BookingWorkflowService.java`, `TransactionalExecutor.java` and `BookingLockService.lockBookingWithFacility()`. Both lock the facility before the booking, check ownership or administrator access, enforce state and timing, save and audit changes. Rescheduling also checks the proposed slot. These are extensions after the first confirmed booking.

## 12 Database changes across the journey

| Step | Reads | Writes |
| --- | --- | --- |
| Register | Normalized email check | New `users` row and `USER_REGISTERED` audit |
| Login | Account by email and ID | No persistent login token or login audit write in `AuthService.login()` |
| Authenticate protected request | Current account by JWT subject | None |
| Browse | `facilities` | None |
| Availability | Facilities, confirmed bookings and maintenance | None |
| Normal successful booking | User, locked facility, maintenance and conflicting bookings | Confirmed booking and `BOOKING_CREATED` audit |
| Normal rejected booking | Reads up to rejection | No booking or ordinary conflict audit |
| Approved override | Protected reads and conflicting bookings | Victim status changes, new booking and related audit events |
| History | Caller-scoped booking records | None |

Flyway defines the database structure before runtime requests. `V1__create_core_schema.sql` creates core tables and constraints; `V2__create_indexes.sql` adds query indexes; `V3__seed_reference_data.sql` supplies sample facilities. `V4__add_maintenance_audit_action.sql` and `V5__add_historical_booking_statuses.sql` extend audit/status support. `V6__enforce_normalized_user_emails.sql` strengthens normalization. `V7__add_email_verification.sql` and `V8__bind_verification_tokens_to_email.sql` add verification storage and email binding. Migrations run during application migration processing, rather than once per request.

Runtime mappings include `User.java` to `users`, `Facility.java` to `facilities`, `Booking.java` to `bookings`, `MaintenancePeriod.java` to `maintenance_periods` and `AuditLog.java` to `audit_logs`. `AuditableEntity.java` supplies shared persistence timestamps.

## 13 Swagger walkthrough

1. Open Swagger and execute registration with a new email. Confirm **Server response** shows 201 and a real account ID.
2. Execute login with the same credentials. Confirm 200 and copy `data.token`.
3. Click **Authorize**, paste only the JWT and authorize.
4. List facilities, choose an actual ID, and inspect its capacity and hours.
5. Read availability for a date within the advance window and choose a free interval.
6. Execute booking creation with the facility, date, both times, participants and an allowed category.
7. Confirm 201, a returned booking ID, `status=CONFIRMED` and an empty displaced ID array for an ordinary booking.
8. Read `/api/v1/bookings/my` or the booking detail endpoint to retrieve the stored booking.
9. On an occupied-slot rejection, request alternatives and submit again using a selected suggestion.

Swagger's **Example Value** is a generated schema illustration. Fields such as `id: 0`, `startTime: "string"` and a populated example `error` do not prove a booking succeeded. After **Execute**, read the **Server response** HTTP code and **Response body**. An actual successful response has `success=true` without a populated error; an actual validation failure has HTTP 400 and `success=false`.

## 14 Source file index

The paths below are relative to the repository root. Framework classes such as `AuthenticationManager`, `PasswordEncoder`, Jackson converters and Spring MVC routing come from dependencies rather than local source files.
- [AdvisoryInspector.java](../src/main/java/com/campus/scheduling/engine/daa/service/AdvisoryInspector.java) - `src/main/java/com/campus/scheduling/engine/daa/service/AdvisoryInspector.java`
- [AllocationDecider.java](../src/main/java/com/campus/scheduling/engine/daa/service/AllocationDecider.java) - `src/main/java/com/campus/scheduling/engine/daa/service/AllocationDecider.java`
- [AllocationDecision.java](../src/main/java/com/campus/scheduling/engine/daa/model/AllocationDecision.java) - `src/main/java/com/campus/scheduling/engine/daa/model/AllocationDecision.java`
- [AllocationRanker.java](../src/main/java/com/campus/scheduling/engine/daa/algorithm/AllocationRanker.java) - `src/main/java/com/campus/scheduling/engine/daa/algorithm/AllocationRanker.java`
- [AllocationRejections.java](../src/main/java/com/campus/scheduling/engine/os/service/AllocationRejections.java) - `src/main/java/com/campus/scheduling/engine/os/service/AllocationRejections.java`
- [AlternativeSlotGenerator.java](../src/main/java/com/campus/scheduling/engine/daa/algorithm/AlternativeSlotGenerator.java) - `src/main/java/com/campus/scheduling/engine/daa/algorithm/AlternativeSlotGenerator.java`
- [AlternativesRequest.java](../src/main/java/com/campus/scheduling/engine/wt/dto/AlternativesRequest.java) - `src/main/java/com/campus/scheduling/engine/wt/dto/AlternativesRequest.java`
- [AlternativesResult.java](../src/main/java/com/campus/scheduling/engine/daa/dto/AlternativesResult.java) - `src/main/java/com/campus/scheduling/engine/daa/dto/AlternativesResult.java`
- [AlternativesService.java](../src/main/java/com/campus/scheduling/engine/daa/service/AlternativesService.java) - `src/main/java/com/campus/scheduling/engine/daa/service/AlternativesService.java`
- [ApiError.java](../src/main/java/com/campus/scheduling/common/response/ApiError.java) - `src/main/java/com/campus/scheduling/common/response/ApiError.java`
- [ApiResponse.java](../src/main/java/com/campus/scheduling/common/response/ApiResponse.java) - `src/main/java/com/campus/scheduling/common/response/ApiResponse.java`
- [AuditableEntity.java](../src/main/java/com/campus/scheduling/engine/dbms/entity/AuditableEntity.java) - `src/main/java/com/campus/scheduling/engine/dbms/entity/AuditableEntity.java`
- [AuditLog.java](../src/main/java/com/campus/scheduling/engine/dbms/entity/AuditLog.java) - `src/main/java/com/campus/scheduling/engine/dbms/entity/AuditLog.java`
- [AuditLogRepository.java](../src/main/java/com/campus/scheduling/engine/dbms/repository/AuditLogRepository.java) - `src/main/java/com/campus/scheduling/engine/dbms/repository/AuditLogRepository.java`
- [AuditService.java](../src/main/java/com/campus/scheduling/engine/dbms/service/AuditService.java) - `src/main/java/com/campus/scheduling/engine/dbms/service/AuditService.java`
- [AuthController.java](../src/main/java/com/campus/scheduling/engine/wt/controller/AuthController.java) - `src/main/java/com/campus/scheduling/engine/wt/controller/AuthController.java`
- [AuthenticatedUser.java](../src/main/java/com/campus/scheduling/engine/wt/security/AuthenticatedUser.java) - `src/main/java/com/campus/scheduling/engine/wt/security/AuthenticatedUser.java`
- [AuthResponse.java](../src/main/java/com/campus/scheduling/engine/wt/dto/AuthResponse.java) - `src/main/java/com/campus/scheduling/engine/wt/dto/AuthResponse.java`
- [AuthService.java](../src/main/java/com/campus/scheduling/engine/wt/service/AuthService.java) - `src/main/java/com/campus/scheduling/engine/wt/service/AuthService.java`
- [BlockedIntervals.java](../src/main/java/com/campus/scheduling/engine/daa/algorithm/BlockedIntervals.java) - `src/main/java/com/campus/scheduling/engine/daa/algorithm/BlockedIntervals.java`
- [Booking.java](../src/main/java/com/campus/scheduling/engine/dbms/entity/Booking.java) - `src/main/java/com/campus/scheduling/engine/dbms/entity/Booking.java`
- [BookingConsistencyChecker.java](../src/main/java/com/campus/scheduling/engine/os/concurrency/BookingConsistencyChecker.java) - `src/main/java/com/campus/scheduling/engine/os/concurrency/BookingConsistencyChecker.java`
- [BookingController.java](../src/main/java/com/campus/scheduling/engine/wt/controller/BookingController.java) - `src/main/java/com/campus/scheduling/engine/wt/controller/BookingController.java`
- [BookingDataService.java](../src/main/java/com/campus/scheduling/engine/dbms/service/BookingDataService.java) - `src/main/java/com/campus/scheduling/engine/dbms/service/BookingDataService.java`
- [BookingLockService.java](../src/main/java/com/campus/scheduling/engine/os/concurrency/BookingLockService.java) - `src/main/java/com/campus/scheduling/engine/os/concurrency/BookingLockService.java`
- [BookingQueryService.java](../src/main/java/com/campus/scheduling/engine/wt/service/BookingQueryService.java) - `src/main/java/com/campus/scheduling/engine/wt/service/BookingQueryService.java`
- [BookingRepository.java](../src/main/java/com/campus/scheduling/engine/dbms/repository/BookingRepository.java) - `src/main/java/com/campus/scheduling/engine/dbms/repository/BookingRepository.java`
- [BookingResponse.java](../src/main/java/com/campus/scheduling/engine/wt/dto/BookingResponse.java) - `src/main/java/com/campus/scheduling/engine/wt/dto/BookingResponse.java`
- [BookingSlot.java](../src/main/java/com/campus/scheduling/engine/dbms/query/BookingSlot.java) - `src/main/java/com/campus/scheduling/engine/dbms/query/BookingSlot.java`
- [BookingView.java](../src/main/java/com/campus/scheduling/engine/os/service/BookingView.java) - `src/main/java/com/campus/scheduling/engine/os/service/BookingView.java`
- [BookingWorkflowResult.java](../src/main/java/com/campus/scheduling/engine/os/service/BookingWorkflowResult.java) - `src/main/java/com/campus/scheduling/engine/os/service/BookingWorkflowResult.java`
- [BookingWorkflowService.java](../src/main/java/com/campus/scheduling/engine/os/service/BookingWorkflowService.java) - `src/main/java/com/campus/scheduling/engine/os/service/BookingWorkflowService.java`
- [ClockConfig.java](../src/main/java/com/campus/scheduling/config/ClockConfig.java) - `src/main/java/com/campus/scheduling/config/ClockConfig.java`
- [ConcurrencyProperties.java](../src/main/java/com/campus/scheduling/engine/os/concurrency/ConcurrencyProperties.java) - `src/main/java/com/campus/scheduling/engine/os/concurrency/ConcurrencyProperties.java`
- [CreateBookingRequest.java](../src/main/java/com/campus/scheduling/engine/wt/dto/CreateBookingRequest.java) - `src/main/java/com/campus/scheduling/engine/wt/dto/CreateBookingRequest.java`
- [CreateBookingResponse.java](../src/main/java/com/campus/scheduling/engine/wt/dto/CreateBookingResponse.java) - `src/main/java/com/campus/scheduling/engine/wt/dto/CreateBookingResponse.java`
- [DatabaseUserDetailsService.java](../src/main/java/com/campus/scheduling/engine/wt/security/DatabaseUserDetailsService.java) - `src/main/java/com/campus/scheduling/engine/wt/security/DatabaseUserDetailsService.java`
- [EmailVerificationService.java](../src/main/java/com/campus/scheduling/engine/wt/service/EmailVerificationService.java) - `src/main/java/com/campus/scheduling/engine/wt/service/EmailVerificationService.java`
- [EmailVerificationToken.java](../src/main/java/com/campus/scheduling/engine/dbms/entity/EmailVerificationToken.java) - `src/main/java/com/campus/scheduling/engine/dbms/entity/EmailVerificationToken.java`
- [EmailVerificationTokenRepository.java](../src/main/java/com/campus/scheduling/engine/dbms/repository/EmailVerificationTokenRepository.java) - `src/main/java/com/campus/scheduling/engine/dbms/repository/EmailVerificationTokenRepository.java`
- [ErrorCode.java](../src/main/java/com/campus/scheduling/common/exception/ErrorCode.java) - `src/main/java/com/campus/scheduling/common/exception/ErrorCode.java`
- [Facility.java](../src/main/java/com/campus/scheduling/engine/dbms/entity/Facility.java) - `src/main/java/com/campus/scheduling/engine/dbms/entity/Facility.java`
- [FacilityAvailability.java](../src/main/java/com/campus/scheduling/engine/wt/dto/FacilityAvailability.java) - `src/main/java/com/campus/scheduling/engine/wt/dto/FacilityAvailability.java`
- [FacilityCompatibilityChecker.java](../src/main/java/com/campus/scheduling/engine/daa/service/FacilityCompatibilityChecker.java) - `src/main/java/com/campus/scheduling/engine/daa/service/FacilityCompatibilityChecker.java`
- [FacilityController.java](../src/main/java/com/campus/scheduling/engine/wt/controller/FacilityController.java) - `src/main/java/com/campus/scheduling/engine/wt/controller/FacilityController.java`
- [FacilityDataService.java](../src/main/java/com/campus/scheduling/engine/dbms/service/FacilityDataService.java) - `src/main/java/com/campus/scheduling/engine/dbms/service/FacilityDataService.java`
- [FacilityQueryService.java](../src/main/java/com/campus/scheduling/engine/wt/service/FacilityQueryService.java) - `src/main/java/com/campus/scheduling/engine/wt/service/FacilityQueryService.java`
- [FacilityRepository.java](../src/main/java/com/campus/scheduling/engine/dbms/repository/FacilityRepository.java) - `src/main/java/com/campus/scheduling/engine/dbms/repository/FacilityRepository.java`
- [FacilityResponse.java](../src/main/java/com/campus/scheduling/engine/wt/dto/FacilityResponse.java) - `src/main/java/com/campus/scheduling/engine/wt/dto/FacilityResponse.java`
- [FreeWindowCalculator.java](../src/main/java/com/campus/scheduling/engine/daa/algorithm/FreeWindowCalculator.java) - `src/main/java/com/campus/scheduling/engine/daa/algorithm/FreeWindowCalculator.java`
- [GlobalExceptionHandler.java](../src/main/java/com/campus/scheduling/common/exception/GlobalExceptionHandler.java) - `src/main/java/com/campus/scheduling/common/exception/GlobalExceptionHandler.java`
- [InvalidCredentialsException.java](../src/main/java/com/campus/scheduling/common/exception/InvalidCredentialsException.java) - `src/main/java/com/campus/scheduling/common/exception/InvalidCredentialsException.java`
- [JwtAuthenticationFilter.java](../src/main/java/com/campus/scheduling/engine/wt/security/JwtAuthenticationFilter.java) - `src/main/java/com/campus/scheduling/engine/wt/security/JwtAuthenticationFilter.java`
- [JwtService.java](../src/main/java/com/campus/scheduling/engine/wt/security/JwtService.java) - `src/main/java/com/campus/scheduling/engine/wt/security/JwtService.java`
- [LockTimeoutApplier.java](../src/main/java/com/campus/scheduling/engine/os/concurrency/LockTimeoutApplier.java) - `src/main/java/com/campus/scheduling/engine/os/concurrency/LockTimeoutApplier.java`
- [LoginRequest.java](../src/main/java/com/campus/scheduling/engine/wt/dto/LoginRequest.java) - `src/main/java/com/campus/scheduling/engine/wt/dto/LoginRequest.java`
- [MaintenanceDataService.java](../src/main/java/com/campus/scheduling/engine/dbms/service/MaintenanceDataService.java) - `src/main/java/com/campus/scheduling/engine/dbms/service/MaintenanceDataService.java`
- [MaintenancePeriod.java](../src/main/java/com/campus/scheduling/engine/dbms/entity/MaintenancePeriod.java) - `src/main/java/com/campus/scheduling/engine/dbms/entity/MaintenancePeriod.java`
- [MaintenancePeriodRepository.java](../src/main/java/com/campus/scheduling/engine/dbms/repository/MaintenancePeriodRepository.java) - `src/main/java/com/campus/scheduling/engine/dbms/repository/MaintenancePeriodRepository.java`
- [OpenApiConfig.java](../src/main/java/com/campus/scheduling/config/OpenApiConfig.java) - `src/main/java/com/campus/scheduling/config/OpenApiConfig.java`
- [PageRequestFactory.java](../src/main/java/com/campus/scheduling/engine/wt/service/PageRequestFactory.java) - `src/main/java/com/campus/scheduling/engine/wt/service/PageRequestFactory.java`
- [PageResponse.java](../src/main/java/com/campus/scheduling/common/response/PageResponse.java) - `src/main/java/com/campus/scheduling/common/response/PageResponse.java`
- [PriorityPolicy.java](../src/main/java/com/campus/scheduling/engine/daa/service/PriorityPolicy.java) - `src/main/java/com/campus/scheduling/engine/daa/service/PriorityPolicy.java`
- [RegisterRequest.java](../src/main/java/com/campus/scheduling/engine/wt/dto/RegisterRequest.java) - `src/main/java/com/campus/scheduling/engine/wt/dto/RegisterRequest.java`
- [RequestAnalysis.java](../src/main/java/com/campus/scheduling/engine/daa/model/RequestAnalysis.java) - `src/main/java/com/campus/scheduling/engine/daa/model/RequestAnalysis.java`
- [RequestValidator.java](../src/main/java/com/campus/scheduling/engine/daa/service/RequestValidator.java) - `src/main/java/com/campus/scheduling/engine/daa/service/RequestValidator.java`
- [RestAccessDeniedHandler.java](../src/main/java/com/campus/scheduling/engine/wt/security/RestAccessDeniedHandler.java) - `src/main/java/com/campus/scheduling/engine/wt/security/RestAccessDeniedHandler.java`
- [RestAuthenticationEntryPoint.java](../src/main/java/com/campus/scheduling/engine/wt/security/RestAuthenticationEntryPoint.java) - `src/main/java/com/campus/scheduling/engine/wt/security/RestAuthenticationEntryPoint.java`
- [RetryPolicy.java](../src/main/java/com/campus/scheduling/engine/os/concurrency/RetryPolicy.java) - `src/main/java/com/campus/scheduling/engine/os/concurrency/RetryPolicy.java`
- [Role.java](../src/main/java/com/campus/scheduling/common/enums/Role.java) - `src/main/java/com/campus/scheduling/common/enums/Role.java`
- [SchedulingApiService.java](../src/main/java/com/campus/scheduling/engine/wt/service/SchedulingApiService.java) - `src/main/java/com/campus/scheduling/engine/wt/service/SchedulingApiService.java`
- [SchedulingController.java](../src/main/java/com/campus/scheduling/engine/wt/controller/SchedulingController.java) - `src/main/java/com/campus/scheduling/engine/wt/controller/SchedulingController.java`
- [SchedulingProperties.java](../src/main/java/com/campus/scheduling/engine/daa/model/SchedulingProperties.java) - `src/main/java/com/campus/scheduling/engine/daa/model/SchedulingProperties.java`
- [SchedulingRequest.java](../src/main/java/com/campus/scheduling/engine/daa/model/SchedulingRequest.java) - `src/main/java/com/campus/scheduling/engine/daa/model/SchedulingRequest.java`
- [SchedulingService.java](../src/main/java/com/campus/scheduling/engine/daa/service/SchedulingService.java) - `src/main/java/com/campus/scheduling/engine/daa/service/SchedulingService.java`
- [SecurityConfig.java](../src/main/java/com/campus/scheduling/config/SecurityConfig.java) - `src/main/java/com/campus/scheduling/config/SecurityConfig.java`
- [SlotInspection.java](../src/main/java/com/campus/scheduling/engine/os/concurrency/SlotInspection.java) - `src/main/java/com/campus/scheduling/engine/os/concurrency/SlotInspection.java`
- [StartBeforeEnd.java](../src/main/java/com/campus/scheduling/common/validation/StartBeforeEnd.java) - `src/main/java/com/campus/scheduling/common/validation/StartBeforeEnd.java`
- [StartBeforeEndValidator.java](../src/main/java/com/campus/scheduling/common/validation/StartBeforeEndValidator.java) - `src/main/java/com/campus/scheduling/common/validation/StartBeforeEndValidator.java`
- [StrongPassword.java](../src/main/java/com/campus/scheduling/common/validation/StrongPassword.java) - `src/main/java/com/campus/scheduling/common/validation/StrongPassword.java`
- [StrongPasswordValidator.java](../src/main/java/com/campus/scheduling/common/validation/StrongPasswordValidator.java) - `src/main/java/com/campus/scheduling/common/validation/StrongPasswordValidator.java`
- [TimeInterval.java](../src/main/java/com/campus/scheduling/engine/daa/model/TimeInterval.java) - `src/main/java/com/campus/scheduling/engine/daa/model/TimeInterval.java`
- [TimeWindowResponse.java](../src/main/java/com/campus/scheduling/engine/wt/dto/TimeWindowResponse.java) - `src/main/java/com/campus/scheduling/engine/wt/dto/TimeWindowResponse.java`
- [TransactionalExecutor.java](../src/main/java/com/campus/scheduling/engine/os/transaction/TransactionalExecutor.java) - `src/main/java/com/campus/scheduling/engine/os/transaction/TransactionalExecutor.java`
- [TransactionLockRegistry.java](../src/main/java/com/campus/scheduling/engine/os/concurrency/TransactionLockRegistry.java) - `src/main/java/com/campus/scheduling/engine/os/concurrency/TransactionLockRegistry.java`
- [TransientFailureClassifier.java](../src/main/java/com/campus/scheduling/engine/os/concurrency/TransientFailureClassifier.java) - `src/main/java/com/campus/scheduling/engine/os/concurrency/TransientFailureClassifier.java`
- [User.java](../src/main/java/com/campus/scheduling/engine/dbms/entity/User.java) - `src/main/java/com/campus/scheduling/engine/dbms/entity/User.java`
- [UserDataService.java](../src/main/java/com/campus/scheduling/engine/dbms/service/UserDataService.java) - `src/main/java/com/campus/scheduling/engine/dbms/service/UserDataService.java`
- [UserRepository.java](../src/main/java/com/campus/scheduling/engine/dbms/repository/UserRepository.java) - `src/main/java/com/campus/scheduling/engine/dbms/repository/UserRepository.java`
- [UserResponse.java](../src/main/java/com/campus/scheduling/engine/wt/dto/UserResponse.java) - `src/main/java/com/campus/scheduling/engine/wt/dto/UserResponse.java`
- [V1__create_core_schema.sql](../src/main/resources/db/migration/V1__create_core_schema.sql) - `src/main/resources/db/migration/V1__create_core_schema.sql`
- [V2__create_indexes.sql](../src/main/resources/db/migration/V2__create_indexes.sql) - `src/main/resources/db/migration/V2__create_indexes.sql`
- [V3__seed_reference_data.sql](../src/main/resources/db/migration/V3__seed_reference_data.sql) - `src/main/resources/db/migration/V3__seed_reference_data.sql`
- [V4__add_maintenance_audit_action.sql](../src/main/resources/db/migration/V4__add_maintenance_audit_action.sql) - `src/main/resources/db/migration/V4__add_maintenance_audit_action.sql`
- [V5__add_historical_booking_statuses.sql](../src/main/resources/db/migration/V5__add_historical_booking_statuses.sql) - `src/main/resources/db/migration/V5__add_historical_booking_statuses.sql`
- [V6__enforce_normalized_user_emails.sql](../src/main/resources/db/migration/V6__enforce_normalized_user_emails.sql) - `src/main/resources/db/migration/V6__enforce_normalized_user_emails.sql`
- [V7__add_email_verification.sql](../src/main/resources/db/migration/V7__add_email_verification.sql) - `src/main/resources/db/migration/V7__add_email_verification.sql`
- [V8__bind_verification_tokens_to_email.sql](../src/main/resources/db/migration/V8__bind_verification_tokens_to_email.sql) - `src/main/resources/db/migration/V8__bind_verification_tokens_to_email.sql`
- [VerificationEmailSender.java](../src/main/java/com/campus/scheduling/engine/wt/service/VerificationEmailSender.java) - `src/main/java/com/campus/scheduling/engine/wt/service/VerificationEmailSender.java`
- [VerificationTokenService.java](../src/main/java/com/campus/scheduling/engine/wt/security/VerificationTokenService.java) - `src/main/java/com/campus/scheduling/engine/wt/security/VerificationTokenService.java`
