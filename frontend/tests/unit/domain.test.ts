import { describe, expect, it, afterEach, vi } from "vitest";
import {
  addDays,
  categories,
  canRequestOverride,
  isAdmin,
  freeAt,
  today,
  validateBooking,
} from "../../src/utils/domain";
import type { BookingInput } from "../../src/types";
const valid = (): BookingInput => ({
  facilityId: 3,
  date: addDays(today(), 1),
  startTime: "10:00",
  endTime: "11:00",
  participantCount: 4,
  category: "STUDENT",
});
afterEach(() => vi.useRealTimers());
describe("booking boundary behavior", () => {
  it("does not accept absent times or inverted intervals", () => {
    expect(validateBooking({ ...valid(), startTime: "" })).toMatch(/both/);
    expect(validateBooking({ ...valid(), endTime: "09:00" })).toMatch(/after/);
  });
  it("checks alignment, duration, date window and participant count", () => {
    expect(validateBooking({ ...valid(), startTime: "10:15" })).toMatch(
      /boundaries/,
    );
    expect(validateBooking({ ...valid(), endTime: "14:00" })).toMatch(
      /between/,
    );
    expect(validateBooking({ ...valid(), participantCount: 0 })).toMatch(
      /participants/,
    );
    expect(validateBooking({ ...valid(), date: addDays(today(), 31) })).toMatch(
      /30 days/,
    );
  });
  it("requires a meaningful override justification", () => {
    expect(
      validateBooking({
        ...valid(),
        overrideRequested: true,
        overrideReason: "short",
      }),
    ).toMatch(/justification/);
  });
  it("accepts the valid normal request", () =>
    expect(validateBooking(valid())).toBeNull());
  it("treats free windows as half-open and requires the whole requested interval", () => {
    const windows = [{ startTime: "10:00:00", endTime: "11:00:00" }];
    expect(freeAt(windows, 600, 660)).toBe(true);
    expect(freeAt(windows, 630, 690)).toBe(false);
    expect(freeAt(windows, 660, 690)).toBe(false);
  });
  it("uses calendar arithmetic across years without a local-time shift", () => {
    expect(addDays("2026-12-31", 1)).toBe("2027-01-01");
    expect(addDays("2028-02-28", 1)).toBe("2028-02-29");
  });
  it("limits student categories and gives administrators institutional access", () => {
    expect(categories("STUDENT")).not.toContain("INSTITUTIONAL_EVENT");
    expect(categories("OTHERS")).toEqual(["OTHERS"]);
    expect(categories("SYSTEM_ADMIN")).toContain("INSTITUTIONAL_EVENT");
  });
  it("uses the campus date rather than the UTC date around midnight", () => {
    vi.useFakeTimers();
    vi.setSystemTime(new Date("2026-11-29T20:00:00Z"));
    expect(today()).toBe("2026-11-30");
  });
});

it("rejects invalid dates, invalid clock values and fractional seconds", () => {
  expect(validateBooking({ ...valid(), date: "2026-02-30" })).toMatch(
    /valid booking date/,
  );
  expect(validateBooking({ ...valid(), startTime: "28:00" })).toMatch(
    /valid start/,
  );
  expect(validateBooking({ ...valid(), startTime: "10:00:00.5" })).toMatch(
    /boundaries/,
  );
});

it("allows faculty-to-student override requests without granting administrative privileges", () => {
  expect(canRequestOverride("FACULTY_STAFF", "FACULTY_STAFF")).toBe(true);
  expect(canRequestOverride("FACULTY_STAFF", "STUDENT")).toBe(false);
  expect(canRequestOverride("FACULTY_STAFF", "OTHERS")).toBe(false);
  expect(canRequestOverride("STUDENT", "STUDENT")).toBe(false);
  expect(canRequestOverride("SYSTEM_ADMIN", "INSTITUTIONAL_EVENT")).toBe(true);
  expect(isAdmin("FACULTY_STAFF")).toBe(false);
});
