import type { Availability, BookingInput, Category, Role, Window } from "../types";
export const sports = [
  "BADMINTON",
  "BASKETBALL",
  "CRICKET",
  "FOOTBALL",
  "TABLE_TENNIS",
] as const;
export const statuses = [
  "WAITLISTED",
  "CONFIRMED",
  "CANCELLED",
  "DISPLACED",
  "COMPLETED",
  "NO_SHOW",
] as const;
export const zone = import.meta.env.VITE_CAMPUS_TIME_ZONE || "Asia/Kolkata";
export const policy = {
  slot: Number(import.meta.env.VITE_SLOT_MINUTES || 30),
  min: Number(import.meta.env.VITE_MIN_BOOKING_MINUTES || 30),
  max: Number(import.meta.env.VITE_MAX_BOOKING_MINUTES || 180),
  advance: Number(import.meta.env.VITE_MAX_ADVANCE_DAYS || 30),
};
export const label = (value: string) =>
  value
    .toLowerCase()
    .replace(/_/g, " ")
    .replace(/\b\w/g, (c) => c.toUpperCase());
export const isAdmin = (role?: Role) =>
  role === "INSTITUTIONAL_ADMIN" || role === "SYSTEM_ADMIN";
export const canRequestOverride = (role?: Role, category?: Category) =>
  isAdmin(role) || (role === "FACULTY_STAFF" && category === "FACULTY_STAFF");
export const categories = (role: Role): Category[] =>
  isAdmin(role)
    ? ["INSTITUTIONAL_EVENT", "FACULTY_STAFF", "STUDENT", "OTHERS"]
    : role === "FACULTY_STAFF"
      ? ["FACULTY_STAFF", "STUDENT", "OTHERS"]
      : role === "STUDENT"
        ? ["STUDENT", "OTHERS"]
        : ["OTHERS"];
export function campusNow() {
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: zone,
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
    hour: "2-digit",
    minute: "2-digit",
    second: "2-digit",
    hourCycle: "h23",
  }).formatToParts(new Date());
  const part = (t: string) => parts.find((p) => p.type === t)?.value;
  return `${part("year")}-${part("month")}-${part("day")}T${part("hour")}:${part("minute")}:${part("second")}`;
}
export const today = () => campusNow().slice(0, 10);
export function addDays(date: string, n: number) {
  const d = new Date(`${date}T12:00:00Z`);
  d.setUTCDate(d.getUTCDate() + n);
  return d.toISOString().slice(0, 10);
}
export const formatDate = (date: string, short = false) =>
  new Intl.DateTimeFormat("en-IN", {
    day: "numeric",
    month: short ? "short" : "long",
    ...(short ? {} : { year: "numeric" }),
    timeZone: "UTC",
  }).format(new Date(`${date}T12:00:00Z`));
export const formatInstant = (instant: string) =>
  new Intl.DateTimeFormat("en-IN", {
    timeZone: zone,
    dateStyle: "medium",
    timeStyle: "short",
  }).format(new Date(instant));
export const time = (v: string) => v.slice(0, 5);
export const minutes = (v: string) =>
  Number(v.slice(0, 2)) * 60 + Number(v.slice(3, 5));
export const clock = (n: number) =>
  `${String(Math.floor(n / 60)).padStart(2, "0")}:${String(n % 60).padStart(2, "0")}`;
export const freeAt = (windows: Window[], start: number, end: number) =>
  windows.some(
    (w) => minutes(w.startTime) <= start && minutes(w.endTime) >= end,
  );
export function canReviewBookedSlot(availability: Availability | undefined, start: number) {
  const end = start + policy.min;
  return !!availability?.bookable &&
    freeAt(availability.overrideWindows ?? [], start, end) &&
    !freeAt(availability.freeWindows, start, end);
}

export function validateBooking(v: BookingInput): string | null {
  if (!v.facilityId || !v.date || !v.startTime || !v.endTime)
    return "Select a facility, date, and both start and end times.";
  if (!validDate(v.date)) return "Choose a valid booking date.";
  if (
    ![v.startTime, v.endTime].every((t) =>
      /^([01]\d|2[0-3]):[0-5]\d(?::[0-5]\d(?:\.\d+)?)?$/.test(t),
    )
  )
    return "Enter valid start and end times.";
  const start = minutes(v.startTime),
    end = minutes(v.endTime),
    duration = end - start;
  if (duration <= 0) return "End time must be after start time.";
  if (
    start % policy.slot ||
    end % policy.slot ||
    [v.startTime, v.endTime].some((t) => Number(t.split(":")[2] || 0) !== 0)
  )
    return `Times must fall on ${policy.slot}-minute boundaries.`;
  if (duration < policy.min || duration > policy.max)
    return `Choose a booking between ${policy.min} and ${policy.max} minutes.`;
  if (`${v.date}T${time(v.startTime)}:00` < campusNow())
    return "The requested start time has already passed.";
  if (v.date > addDays(today(), policy.advance))
    return `Choose a date within ${policy.advance} days.`;
  if (
    !Number.isInteger(v.participantCount) ||
    v.participantCount < 1 ||
    v.participantCount > 10000
  )
    return "Enter a valid number of participants.";
  if (v.overrideRequested && (v.overrideReason || "").trim().length < 20)
    return "An override needs a justification of at least 20 characters.";
  return null;
}

export function validDate(value: string): boolean {
  if (!/^\d{4}-\d{2}-\d{2}$/.test(value)) return false;
  const parsed = new Date(`${value}T12:00:00Z`);
  return (
    Number.isFinite(parsed.getTime()) &&
    parsed.toISOString().slice(0, 10) === value
  );
}
export function inputDate(value: string | null): string {
  return value && validDate(value) ? value : today();
}
