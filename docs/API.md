# API Reference

Base path: `/api/v1`. All bodies are JSON. Times are campus-local (`"HH:mm"`), dates are `YYYY-MM-DD`.
Interactive documentation: `/swagger-ui.html` (when `SWAGGER_ENABLED=true`).

## Envelope

```json
{ "success": true,  "data": { }, "timestamp": "2026-11-02T09:00:00Z" }
{ "success": false, "error": { "code": "BOOKING_CONFLICT", "message": "...", "path": "/api/v1/bookings",
                               "violations": [ { "field": "endTime", "message": "..." } ] },
  "timestamp": "2026-11-02T09:00:00Z" }
```

Lists are returned as `{ content, page, size, totalElements, totalPages, first, last }`. Common query
parameters: `page` (from 0), `size` (default 20, maximum 100), `sort`, `direction` (`asc`/`desc`). Only the
documented sort fields are accepted; others return 400.

Authenticated requests send `Authorization: Bearer <token>`.

## Roles

`STUDENT`, `FACULTY_STAFF`, `INSTITUTIONAL_ADMIN`, `SYSTEM_ADMIN`. "Admin" below means either admin role unless
stated.

## Endpoints

| Method and path | Access | Notes |
|---|---|---|
| `POST /auth/register` | public | Body: `name`, `email`, `password` (10–72 chars, a letter and a digit), optional `role` (`STUDENT` default, or `FACULTY_STAFF`). Admin roles: 403. |
| `POST /auth/login` | public | Body: `email`, `password`. Returns `token`, `tokenType`, `expiresAt`, `user`. |
| `GET /facilities` | any user | Filters: `sportType`, `minCapacity`, `name`, `active` (admins only). Sort: `name`, `sportType`, `capacity`, `location`, `id`. Non-admins see active facilities only. |
| `GET /facilities/{id}` | any user | Inactive facilities: 404 for non-admins. |
| `GET /facilities/availability?date=` | any user | Required `date` (today to 30 days ahead). Optional `facilityId`, `sportType`, paging. Returns `freeWindows` per facility (advisory). |
| `POST /bookings` | any user | See below. 201 with `Location`. |
| `GET /bookings/{id}` | owner or admin | Others: 404. |
| `GET /bookings/my` | any user | Filters: `status`, `fromDate`, `toDate`. Sort: `date`, `startTime`, `status`, `createdAt`, `id`. Newest first by default. |
| `GET /bookings` | admin | Filters: `userId`, `facilityId`, `sportType`, `status`, `category`, `fromDate`, `toDate`. |
| `PATCH /bookings/{id}/cancel` | owner or admin | Optional body `{ "reason": "..." }`. Only `CONFIRMED` bookings that have not ended. |
| `PATCH /bookings/{id}/reschedule` | owner or admin | Body: `newDate`, `newStartTime`, `newEndTime`, optional `reason`. Same facility; no override possible. |
| `POST /scheduling/alternatives` | any user | Same fields as a booking plus optional `excludeBookingId` (your own booking, when rescheduling). Returns the decision for the requested slot and ranked alternatives (advisory). |
| `POST /scheduling/optimize` | admin | Body: `{ "requests": [ ... up to 200 items ... ] }`, each with `facilityId`, `date`, `startTime`, `endTime`, `participantCount`, `category`, optional `requesterRole`. Returns a plan; books nothing. |
| `POST /admin/facilities` | admin | Body: `name`, `sportType`, `location`, `capacity`, `openingTime`, `closingTime`, optional `restrictions`. Audited. |
| `PATCH /admin/facilities/{id}` | admin | Any subset of the same fields plus `active`. Audited with a before/after diff. Existing bookings are not touched. |
| `POST /admin/facilities/{id}/maintenance` | admin | Body: `startDateTime`, `endDateTime` (`2026-11-02T08:00:00`), `reason`. Lists overlapping confirmed bookings; does not cancel them. |
| `GET /admin/audit-logs` | `SYSTEM_ADMIN` | Filters: `actorId`, `action`, `entityType`, `entityId`, `from`, `to` (ISO instants, `from` inclusive, `to` exclusive). Newest first. |
| `GET /admin/performance` | `SYSTEM_ADMIN` | Optional `fromDate`, `toDate` (max 366 days). Per-operation counters and timings of this instance, plus booking summaries. |
| `GET /actuator/health`, `/actuator/info` | public | |
| `GET /actuator/**` (metrics) | `SYSTEM_ADMIN` | |

### Create a booking

```http
POST /api/v1/bookings
{
  "facilityId": 3, "date": "2026-11-05", "startTime": "10:00", "endTime": "11:00",
  "participantCount": 4, "category": "STUDENT", "purpose": "Practice",
  "overrideRequested": false, "overrideReason": null
}
```

Response (201): `{ booking: { id, userId, facilityId, facilityName, bookingDate, startTime, endTime, participantCount,
category, status, priorityWeight, policyReference, purpose, statusReason, createdAt, updatedAt },
displacedBookingIds: [] }`.

Rules: start and end on 30-minute boundaries, 30 to 180 minutes, not in the past, at most 30 days ahead, inside
operating hours, no maintenance overlap, participants within capacity, category allowed for your role.

A priority override (`overrideRequested: true` with `overrideReason`) can only succeed for the configured admin
roles and only when every override rule in the README is satisfied.

## Booking statuses

`CONFIRMED` (holds the slot), `CANCELLED`, `DISPLACED` (removed by an audited override), `COMPLETED` and `NO_SHOW`
(historical outcomes, set by the dataset importer). Only `CONFIRMED` blocks a slot.

## Error codes

| HTTP | `error.code` | Meaning |
|---|---|---|
| 400 | `VALIDATION_ERROR` | Missing or invalid fields; see `violations`. Also unsupported sort field or inverted range. |
| 400 | `MALFORMED_REQUEST` | Unreadable JSON or an unknown enum value |
| 401 | `AUTHENTICATION_REQUIRED` | Missing, invalid or expired token, or deactivated account |
| 401 | `INVALID_CREDENTIALS` | Login failed (one generic message for every cause) |
| 403 | `ACCESS_DENIED` | Role not permitted, category not permitted, override policy denied |
| 404 | `RESOURCE_NOT_FOUND` | Unknown id, unknown path, or not yours |
| 405 / 415 | `METHOD_NOT_ALLOWED` / `UNSUPPORTED_MEDIA_TYPE` | |
| 409 | `BOOKING_CONFLICT` | Slot overlaps a confirmed booking, or an override was refused |
| 409 | `DUPLICATE_RESOURCE` | Email or facility name already exists |
| 409 | `INVALID_STATE_TRANSITION` | For example cancelling an already cancelled booking |
| 409 | `CONCURRENT_MODIFICATION` | Version conflict persisted after retries |
| 409 | `DATA_INTEGRITY_VIOLATION` | Database constraint rejected the change |
| 422 | `BUSINESS_RULE_VIOLATION` | Duration, grid, hours, capacity, maintenance, past or too-distant date |
| 503 | `RESOURCE_BUSY` | Lock timeout or deadlock persisted after retries; sent with `Retry-After: 1`. Safe to retry. |
| 500 | `INTERNAL_ERROR` | Unexpected error; details are logged server-side only |

## Booking waitlist

All waitlist endpoints require authentication.

| Method and path | Behavior |
|---|---|
| `POST /api/v1/waitlist` | Join an occupied slot using the booking fields `facilityId`, `date`, `startTime`, `endTime`, `participantCount`, `category`, and optional `purpose`. Returns the existing entry if you are already waiting for the same slot. |
| `GET /api/v1/waitlist/my` | List your entries. A populated `promotedBookingId` identifies the confirmed booking. |
| `PATCH /api/v1/waitlist/{id}/leave` | Remove your pending entry. Returns HTTP 204 on success. |

When a cancellation, reschedule, or priority override frees time, the server checks overlapping waitlist entries in priority order. Accounts with a stored `@kletech.ac.in` email address go first, followed by other accounts, including `@gmail.com`. Earlier joins go first within each group. The server checks that the requested slot is valid and available before creating a confirmed booking.
