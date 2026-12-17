# Campus Sport frontend

A React and TypeScript application for the existing campus scheduling backend. It uses Vite, Tailwind CSS, React Router, Axios, TanStack Query, Lucide icons, self hosted Inter fonts, and Recharts loaded only for reporting. Sports artwork is local SVG; no external image service or font CDN is needed.

## Run locally

Start the existing Spring Boot backend from the repository root:

```powershell
mvn spring-boot:run
```

In a separate terminal:

```powershell
cd frontend
npm ci
Copy-Item .env.example .env.local
npm run dev
```

Open http://localhost:3000. Node 22.12 or newer is required by the installed build tools; development was verified with Node 24.14.1 and npm 11.12.1. Package versions are recorded in package-lock.json. The frontend uses the existing API routes. Faculty override eligibility is enforced by backend policy; the faculty override update requires a backend restart.

By default the browser requests `/api/v1` on the frontend origin. Vite proxies `/api` to `http://localhost:8080`, avoiding development CORS changes. `API_PROXY_TARGET` can change that backend target. Restart Vite after environment changes.

`VITE_API_BASE_URL` can point to a different backend origin. For direct cross-origin calls, configure the backend `CORS_ALLOWED_ORIGINS` with the frontend's exact origin. Environment variables prefixed with VITE are public client configuration and must never contain secrets.

Match `VITE_CAMPUS_TIME_ZONE` to the backend's `app.scheduling.time-zone`, or to its server timezone when that setting is omitted. Default frontend zone is Asia/Kolkata. Match the slot size, booking duration, and advance window variables to backend policy. These values provide form hints and validation; the backend always makes the final decision. The current API does not expose a scheduling-policy discovery endpoint.

## Pages

| Route | Purpose | Access |
| --- | --- | --- |
| `/login`, `/register` | Password visibility, validation, API errors and sign in | Public |
| `/` | Personalized dashboard, returned counts, upcoming and recent reservations | Signed in |
| `/facilities` | Search, sport and capacity filters, paginated facility cards | Signed in |
| `/facilities/:id` | Capacity, hours, restrictions and date-specific free windows | Signed in |
| `/book` | Five guided steps followed by the actual backend booking result | Signed in |
| `/bookings` | History, filters, details, cancellation and rescheduling | Signed in |
| `/calendar` | Daily and weekly facility availability with booking links | Signed in |
| `/profile` | Account summary, campus timezone, session expiry and logout | Signed in |
| `/admin/bookings` | Search all bookings, cancel and reschedule authorized reservations | Institutional or system admin |
| `/admin/facilities` | Create and edit facilities, hours, restrictions and active status | Institutional or system admin |
| `/admin/maintenance` | Schedule maintenance with confirmation and reported booking overlaps | Institutional or system admin |
| `/admin/reports` | Date-range booking counts, facility/category summaries and transaction metrics | System admin only |
| `/admin/audit` | Filtered, paginated audit events with metadata details | System admin only |

The sidebar collapses on desktop. Mobile navigation uses a modal drawer. Dialogs use native modal focus management and Escape handling, with closing disabled while writes are pending. Reduced motion is respected. Tables and calendars scroll inside their own containers on small screens.

## APIs integrated

All API requests are in `src/api` and relative to the configured `/api/v1` base:

- `POST /auth/register` and `POST /auth/login`.
- `GET /facilities`, `GET /facilities/{id}` and `GET /facilities/availability`.
- `GET /bookings/my`, `GET /bookings/{id}` through the service layer, and administrative `GET /bookings`.
- `POST /bookings`, `PATCH /bookings/{id}/cancel` and `PATCH /bookings/{id}/reschedule`.
- `POST /scheduling/alternatives`, including advisory override eligibility checks.
- `POST /admin/facilities` and `PATCH /admin/facilities/{id}`.
- `POST /admin/facilities/{id}/maintenance`.
- `GET /admin/performance` and `GET /admin/audit-logs` for system administrators.

The shared client unwraps the backend's success/data/error envelope and preserves field violations. Error messages cover 400, 401, 403, 404, 409, 422, 500 and 503, as well as timeouts and network failures. There are no automatic retries of writes. Query keys share matching reads and prevent duplicate concurrent fetches. Relevant booking, availability, facility, report and audit queries are invalidated after successful changes.

## Booking and concurrency behavior

A free availability window is a preview, not a reservation. The UI never marks a booking confirmed based on its calendar. Confirmation and the booking reference come only from `POST /bookings`. An in-flight guard and disabled submit controls prevent accidental duplicate create calls. If a response is interrupted, the interface tells the user to inspect booking history before trying again, since the server might already have committed.

A 409 response stays on the review screen with the backend's explanation. The user can request alternatives through the scheduling API, select a suggestion, then explicitly submit another booking. No frontend allocation or optimization algorithm is implemented. Selecting an alternative alone does not reserve it.

Authorized faculty may request a Faculty/Staff override of student bookings; administrators retain broader configured override permissions. A separate justification is required. The UI obtains the backend's advisory allocation decision, displays eligible or rejected status and potential displaced booking IDs, then requires a second confirmation. Changing request fields invalidates the preview, and a late response is associated with the exact request checked. The create endpoint rechecks everything under its database lock. The final displaced list comes from its response.

Cancellation and rescheduling use explicit dialogs, wait for server success, and refresh the schedule. A rejected reschedule leaves the original reservation intact on the backend.

## Authentication and authorization

The server-returned token and account summary are stored in sessionStorage for the current tab session. JWTs and passwords are not logged. The HTTP client adds Authorization headers only to authenticated API requests. Logout and protected-route 401 responses clear the session and query cache; an expiry timer also ends expired sessions.

Navigation and routes check roles for usability. Backend route, ownership, category and override checks remain authoritative. Public signup creates student accounts. System administrators can review legacy accounts and approve or revoke faculty permissions from Faculty access after checking the official staff roster. The V9 migration puts existing faculty accounts in pending review with student permissions. Sign in again after approval to refresh the browser's role display. Because the backend has no current-user endpoint, the displayed account summary comes from login and does not automatically refresh role or name changes; server authorization continues to use current database permissions on each authenticated request.

## Data scope and unsupported backend features

- Notifications, general user management, profile editing, password recovery and email verification have no exposed controller endpoints. Corresponding nonfunctional controls are not shown. Email verification service classes alone do not make a usable verification HTTP flow.
- The maintenance API can create a window and return impacted bookings, but cannot list, edit or delete maintenance periods. The maintenance page shows its latest successful create response for the current page session, not invented maintenance history. Existing overlapping bookings are reported, not automatically cancelled.
- Availability returns free windows, not the reason for every blocked interval. The calendar labels other cells Unavailable; it does not falsely identify bookings or maintenance. Maintenance-specific markers require a maintenance read API.
- Reporting provides counts by status, facility and category, plus instance-scoped transaction metrics. Occupied-hour utilization, sport-wise aggregation and booking trends are not reported or invented. Instance metrics are presented separately from the selected booking-summary dates.
- Availability selectors load the first 100 facility matches. Facility discovery and administration tables have server pagination; the booking page supports a facility ID passed from any discovery result. For campuses with more than 100 facilities, a paginated searchable picker is a useful extension for the calendar and maintenance selectors.
- Dashboard confirmed counts are explicitly scoped from today onward and may include an earlier session today. Completed counts use only the actual COMPLETED status; elapsed confirmed bookings are not relabeled as completed. The upcoming card selects future starts from the first 100 confirmed results; booking history remains paginated.
- Local policy hints mirror the checked-in defaults. Backend changes remain authoritative and may return 422 even if the client-side checks passed.

## Structure

```text
frontend/
  src/
    api/                 typed client and auth, facilities, booking, scheduling, admin services
    components/          layout, branding, sport art, cards, tables, actions and common controls
    context/             authentication and toast providers
    hooks/               shared query keys and schedule invalidation
    pages/               authentication, dashboard, facilities, calendar, booking and admin pages
    types/               API request and response contracts
    utils/               campus-date arithmetic, formatting and booking validation
    styles/              Tailwind entry and responsive component styles
  tests/unit/            booking boundaries, role categories and date behavior
  tests/e2e/             API-fixture browser workflows and responsive regressions
  public/favicon.svg     local app identity
  .env.example           public configuration example
```

The existing files changed are `.gitignore`, which now ignores frontend dependency, build and test output, and the root `README.md`, which links to this guide.

## Verification

```powershell
npm run build
npm test
npm run test:proxy
npm run test:e2e
```

Verified on 29 November 2026: production build passed, 9 unit tests passed, 14 browser tests passed, and the development proxy smoke check passed. Desktop and mobile dashboard screenshots were reviewed.

The build includes strict TypeScript checking and a production Vite bundle. Unit tests check missing/inverted times, alignment, duration, advance windows, participant counts, override justification, half-open availability, role categories and campus dates around midnight.

Browser tests use controlled fixtures only inside `tests/e2e`; production pages always use actual APIs. They exercise registration/login, student access restrictions, authenticated create requests, disabled submission, real returned references, 409 conflict handling, selecting and submitting alternatives, cancellation confirmation, rescheduling field names, advisory override checks, maintenance overlap follow-up, report counts, audit records, mobile navigation, calendar booking links, offline errors, 401 logout and desktop/mobile overflow.

The Playwright configuration uses installed Microsoft Edge on Windows when found; otherwise use Playwright's Chromium:

```powershell
npx playwright install chromium
npm run test:e2e
```

The local backend health check was unreachable during implementation, so authenticated live database integration could not be verified. Start the backend and run the manual acceptance steps below with a real account. Fixture results do not establish database locking correctness; the existing backend owns that behavior.

## Manual live acceptance

1. Start Spring Boot and the frontend. Register a student, then log in.
2. Find an existing facility and choose a future free interval within its hours.
3. Complete the guided booking. Confirm that the returned reference exists in My bookings.
4. Attempt the same occupied interval using another account. Expect a backend rejection, then request and select alternatives.
5. Reschedule and cancel real test reservations and verify the returned status in history.
6. With an authorized administrator account, create/edit a facility and schedule maintenance; inspect any reported overlap IDs before taking follow-up action.
7. With a system administrator account, inspect the reporting range and audit viewer. Verify ordinary students cannot access these endpoints directly.
8. With two independent accounts, submit competing requests and confirm the UI reflects the backend's actual outcomes. The frontend makes no concurrency guarantees independently of the server.

## Production build

`npm run build` emits `frontend/dist`. Serve it with an SPA fallback to index.html. Reverse proxy `/api` to the backend on the same origin, or set the public API base before building and configure backend CORS. Vite's development proxy is not included in production output. Keep TLS and backend secrets on the server. This repository implementation does not publish or deploy the app.
## Appearance

Use the sun or moon button in the app header or on either authentication screen to switch themes. Profile & settings offers Light, Dark, and System choices. Light remains the default until a preference is selected. System tracks device appearance changes while the application is open.

The choice is stored in localStorage under `campus-sport-theme`, synchronized across browser tabs, and retained on logout. A small public initialization script applies saved preferences before React loads to prevent a light flash. When storage is unavailable, theme switching continues to work for the current page session.

Dark styling covers public authentication, the workspace shell, forms, dialogs, facility artwork, booking statuses, availability cells, skeletons, errors, toasts, and administrative tables. Report grids, labels, bars and tooltips use shared theme colors. No backend or dependency changes are needed.

Dark-mode verification on 30 November 2026: production build passed, all 12 unit tests and all 18 browser tests passed. Theme checks cover keyboard toggling, persistence across navigation and reloads, cross-tab synchronization, system appearance changes, logout, initialization before React, and desktop/mobile dark layouts. Dark dashboard and report screenshots were reviewed.

## Faculty priority overrides

Restart the Spring Boot backend after updating this policy, then refresh the frontend. In booking Step 4 Session details, choose Faculty Staff, enable **Request faculty priority override**, and enter the **Required justification**. In Step 5 select **Check override eligibility**, review the potential displaced reservations, and explicitly confirm the override request. Purpose text does not enable an override.

The backend permits faculty overrides only for Faculty/Staff requests displacing student-category reservations. Faculty cannot displace faculty, institutional-event, or other-category reservations and receive no administrator access. All existing priority, minimum notice, duration, capacity, maintenance, transaction and audit checks remain in effect. With the default two-hour notice, an existing booking starting at 19:00 must be overridden by 17:00 campus time or earlier. Restart the backend even if the frontend hot reloads successfully.

Faculty override verification on 1 December 2026: 201 backend unit tests, 9 PostgreSQL override integration tests, 13 frontend unit tests, and 20 browser tests passed; the production frontend build passed. Booking integration tests mock external email delivery only and use the configured campus_scheduling_test database for scheduling, status changes, and audit records.
