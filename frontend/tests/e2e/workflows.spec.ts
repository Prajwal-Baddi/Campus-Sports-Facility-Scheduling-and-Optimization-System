import { test, expect } from "@playwright/test";
import type { Page, Route } from "@playwright/test";
import type { BookingInput, Booking, Facility, Role } from "../../src/types";
const tomorrow = () => {
  const parts = new Intl.DateTimeFormat("en-CA", {
    timeZone: "Asia/Kolkata",
    year: "numeric",
    month: "2-digit",
    day: "2-digit",
  }).formatToParts(new Date());
  const get = (key: string) => parts.find((p) => p.type === key)!.value;
  const d = new Date(`${get("year")}-${get("month")}-${get("day")}T12:00:00Z`);
  d.setUTCDate(d.getUTCDate() + 1);
  return d.toISOString().slice(0, 10);
};
const facility: Facility = {
  id: 3,
  name: "Badminton Court 1",
  sportType: "BADMINTON",
  location: "Indoor Sports Hall",
  capacity: 6,
  openingTime: "06:00:00",
  closingTime: "22:00:00",
  active: true,
  restrictions: "Non-marking indoor shoes only.",
  createdAt: new Date().toISOString(),
  updatedAt: new Date().toISOString(),
};
const makeBooking = (): Booking => ({
  id: 125,
  userId: 42,
  facilityId: 3,
  facilityName: facility.name,
  bookingDate: tomorrow(),
  startTime: "10:00:00",
  endTime: "11:00:00",
  participantCount: 4,
  category: "STUDENT",
  status: "CONFIRMED",
  priorityWeight: 10,
  policyReference: "CATEGORY_WEIGHTS:STUDENT",
  createdAt: new Date().toISOString(),
  updatedAt: new Date().toISOString(),
});
function session(role: Role = "STUDENT") {
  return {
    token: "test-only-token",
    tokenType: "Bearer",
    expiresAt: new Date(Date.now() + 3600000).toISOString(),
    user: {
      id: 42,
      name: "Aarav Sharma",
      email: "test@example.com",
      role,
      active: true,
      createdAt: new Date().toISOString(),
    },
  };
}
async function signedIn(page: Page, role: Role = "STUDENT") {
  await page.addInitScript(
    (value) =>
      sessionStorage.setItem("campus-sport-session", JSON.stringify(value)),
    session(role),
  );
}
async function mockBackend(
  page: Page,
  options: {
    conflict?: boolean;
    bookedSlotForOverride?: boolean;
    offline?: boolean;
    unauthorized?: boolean;
    role?: Role;
    currentRole?: Role;
  } = {},
) {
  let booking = makeBooking();
  let facilityRecord = { ...facility };
  const calls: {
    method: string;
    path: string;
    body: unknown;
    auth?: string;
  }[] = [];
  let creates = 0;
  await page.route("**/api/v1/**", async (route: Route) => {
    const req = route.request(),
      url = new URL(req.url()),
      path = url.pathname.replace("/api/v1", ""),
      method = req.method();
    const body = req.postData() ? req.postDataJSON() : undefined;
    calls.push({ method, path, body, auth: req.headers().authorization });
    const ok = (data: unknown, status = 200) =>
      route.fulfill({
        status,
        json: { success: true, data, timestamp: new Date().toISOString() },
      });
    const failure = (status: number, code: string, message: string) =>
      route.fulfill({
        status,
        json: {
          success: false,
          error: { code, message },
          timestamp: new Date().toISOString(),
        },
      });
    const paged = (content: unknown[]) => ({
      content,
      page: Number(url.searchParams.get("page") || 0),
      size: Number(url.searchParams.get("size") || 10),
      totalElements: content.length,
      totalPages: content.length ? 1 : 0,
      first: true,
      last: true,
    });
    if (options.offline) return route.abort("connectionrefused");
    if (options.unauthorized)
      return failure(
        401,
        "AUTHENTICATION_REQUIRED",
        "Authentication is required.",
      );
    if (path === "/auth/register") return ok(session().user, 201);
    if (path === "/auth/login") return ok(session(options.role));
    if (path === "/auth/me" && options.currentRole) {
      return ok(session(options.currentRole).user);
    }
    if (path === "/facilities/availability")
      return ok(
        paged([
          {
            facilityId: 3,
            facilityName: facility.name,
            sportType: facility.sportType,
            location: facility.location,
            date: url.searchParams.get("date"),
            openingTime: facility.openingTime,
            closingTime: facility.closingTime,
            bookable: true,
            freeWindows: options.bookedSlotForOverride
              ? [{ startTime: "06:00:00", endTime: "10:00:00" }, { startTime: "11:00:00", endTime: "12:00:00" }]
              : [{ startTime: "06:00:00", endTime: "22:00:00" }],
            overrideWindows: options.bookedSlotForOverride
              ? [{ startTime: "06:00:00", endTime: "12:00:00" }]
              : [],
          },
        ]),
      );
    if (path === "/facilities") return ok(paged([facilityRecord]));
    if (path === "/facilities/3") return ok(facilityRecord);
    if (path === "/bookings/my" || (path === "/bookings" && method === "GET")) {
      const status = url.searchParams.get("status");
      return ok(paged(!status || status === booking.status ? [booking] : []));
    }
    if (path === "/bookings" && method === "POST") {
      creates++;
      await new Promise((resolve) => setTimeout(resolve, 250));
      if (options.conflict && creates === 1)
        return failure(
          409,
          "BOOKING_CONFLICT",
          "The requested slot conflicts with an existing booking.",
        );
      const v = body as BookingInput;
      booking = {
        ...booking,
        startTime: v.startTime,
        endTime: v.endTime,
        participantCount: v.participantCount,
        bookingDate: v.date,
        category: v.category,
        priorityWeight:
          v.category === "FACULTY_STAFF"
            ? 20
            : v.category === "INSTITUTIONAL_EVENT"
              ? 30
              : 10,
        policyReference: `${v.overrideRequested ? "PRIORITY_OVERRIDE" : "CATEGORY_WEIGHTS"}:${v.category}`,
      };
      return ok(
        { booking, displacedBookingIds: v.overrideRequested ? [88] : [] },
        201,
      );
    }
    if (path.endsWith("/cancel")) {
      booking = { ...booking, status: "CANCELLED" };
      return ok(booking);
    }
    if (path.endsWith("/reschedule")) {
      booking = {
        ...booking,
        startTime: body.newStartTime,
        endTime: body.newEndTime,
        bookingDate: body.newDate,
      };
      return ok(booking);
    }
    if (path === "/scheduling/alternatives")
      return ok({
        requestedSlotAvailable: !options.conflict,
        requestedDecision: {
          outcome: body.overrideRequested ? "ALLOCATE_WITH_OVERRIDE" : "REJECT",
          requestWeight: 30,
          displacedBookingIds: body.overrideRequested ? [88] : [],
          rejectionReasons: [],
        },
        alternatives: [
          {
            rank: 1,
            facilityId: 3,
            facilityName: facility.name,
            date: tomorrow(),
            startTime: "11:00:00",
            endTime: "12:00:00",
            location: facility.location,
            capacity: 6,
            sameFacility: true,
            startShiftMinutes: 60,
            score: 1,
          },
        ],
      });
    if (path === "/admin/performance")
      return ok({
        generatedAt: new Date().toISOString(),
        metricsScope: "This server instance since startup",
        fromDate: tomorrow(),
        toDate: tomorrow(),
        bookingsByStatus: [
          { status: "CONFIRMED", bookingCount: 7 },
          { status: "CANCELLED", bookingCount: 2 },
        ],
        confirmedBookingsByFacility: [
          { facilityId: 3, facilityName: facility.name, bookingCount: 7 },
        ],
        confirmedBookingsByCategory: [{ category: "STUDENT", bookingCount: 7 }],
        operations: [],
      });
    if (path === "/admin/audit-logs")
      return ok(
        paged([
          {
            id: 4,
            actorId: 42,
            actorName: "Aarav Sharma",
            action: "BOOKING_CREATED",
            entityType: "BOOKING",
            entityId: 125,
            occurredAt: new Date().toISOString(),
            metadata: '{"facilityId":3}',
          },
        ]),
      );
    if (path.endsWith("/maintenance"))
      return ok(
        {
          id: 10,
          facilityId: 3,
          ...body,
          createdAt: new Date().toISOString(),
          overlappingConfirmedBookingIds: [125],
          overlapListComplete: false,
        },
        201,
      );
    if (path.startsWith("/admin/facilities")) {
      facilityRecord = { ...facilityRecord, ...body };
      return ok(facilityRecord);
    }
    return failure(404, "RESOURCE_NOT_FOUND", "Test fixture route not found.");
  });
  return calls;
}
async function reviewBooking(page: Page, admin = false) {
  await page.goto(
    `/book?facilityId=3&date=${tomorrow()}&startTime=10:00&endTime=11:00`,
  );
  await expect(
    page.getByRole("heading", { name: "Choose a facility", exact: true }),
  ).toBeVisible();
  await page.getByRole("button", { name: "Continue", exact: true }).click();
  await page.getByRole("button", { name: "Continue", exact: true }).click();
  await page.getByRole("button", { name: "Continue", exact: true }).click();
  await page.getByLabel("Number of participants").fill("4");
  if (admin) {
    await page.getByLabel("Request institutional priority override").check();
    await page
      .getByLabel("Required justification")
      .fill(
        "University tournament requires this court for the scheduled final.",
      );
  }
  await page.getByRole("button", { name: "Continue", exact: true }).click();
  await expect(
    page.getByRole("heading", { name: "Review & book", exact: true }),
  ).toBeVisible();
}

test("profile refreshes a cached student role after the backend classifies the account as Others", async ({
  page,
}) => {
  await signedIn(page, "STUDENT");
  const calls = await mockBackend(page, { currentRole: "OTHERS" });
  await page.goto("/profile");
  await expect(page.locator("dl").getByText("Others", { exact: true })).toBeVisible();
  expect(calls.find((call) => call.path === "/auth/me")?.auth).toBe(
    "Bearer test-only-token",
  );
});

test("public registration then login stores the returned session and protects administrative routes", async ({
  page,
}) => {
  const calls = await mockBackend(page);
  await page.goto("/register");
  await expect(page.getByLabel("University role")).toHaveCount(0);
  await page.getByLabel("Full name").fill("Aarav Sharma");
  await page.getByLabel("Email address").fill("test@example.com");
  await page.getByLabel("Password", { exact: true }).fill("CampusPlay2026!");
  await page
    .getByRole("button", { name: "Create account", exact: true })
    .click();
  await expect(page).toHaveURL(/\/login$/);
  await page.getByLabel("Email address").fill("test@example.com");
  await page.getByLabel("Password", { exact: true }).fill("CampusPlay2026!");
  await page.getByRole("button", { name: "Sign in", exact: true }).click();
  await expect(
    page.getByRole("heading", { name: "Welcome back, Aarav." }),
  ).toBeVisible();
  await expect(
    page.getByRole("link", { name: "Facility management" }),
  ).toHaveCount(0);
  await page.goto("/admin/reports");
  await expect(
    page.getByRole("heading", { name: "This page needs administrator access" }),
  ).toBeVisible();
  expect(calls.filter((c) => c.path === "/admin/performance")).toHaveLength(0);
  expect(calls.find((c) => c.path === "/auth/register")?.body).not.toHaveProperty("role");
});
test("system administrator can find and approve a student account for faculty access", async ({ page }) => {
  await signedIn(page, "SYSTEM_ADMIN");
  await mockBackend(page);
  const account = {
    id: 18,
    name: "Campus Staff",
    email: "staff@example.com",
    assignedRole: "STUDENT",
    effectiveRole: "STUDENT",
    approved: false,
    active: true,
  };
  const admin = { ...account, id: 19, email: "admin@example.com", assignedRole: "SYSTEM_ADMIN", effectiveRole: "SYSTEM_ADMIN" };
  const legacyFaculty = { ...account, id: 20, email: "legacy@example.com", assignedRole: "FACULTY_STAFF", effectiveRole: "OTHERS" };
  const accounts = [account, admin, legacyFaculty];
  const decisions: unknown[] = [];
  await page.route("**/api/v1/admin/faculty-access*", async (route) => {
    if (route.request().method() === "PATCH") {
      decisions.push(route.request().postDataJSON());
      account.approved = true;
      account.assignedRole = "FACULTY_STAFF";
      account.effectiveRole = "FACULTY_STAFF";
      return route.fulfill({ json: { success: true, data: account } });
    }
    const search = new URL(route.request().url()).searchParams.get("search");
    const content = search ? accounts.filter((row) => row.email.includes(search)) : accounts;
    return route.fulfill({
      json: {
        success: true,
        data: { content, totalElements: content.length, totalPages: 1 },
      },
    });
  });

  await page.goto("/admin/faculty-access");
  await expect(page.getByRole("cell", { name: "Student", exact: true })).toBeVisible();
  await expect(page.getByRole("button", { name: "Review admin@example.com" })).toBeDisabled();
  const legacyRow = page.getByRole("row").filter({ hasText: "legacy@example.com" });
  await expect(legacyRow.getByRole("cell", { name: "Others", exact: true })).toBeVisible();
  await expect(legacyRow.getByRole("cell", { name: "Pending review", exact: true })).toBeVisible();
  await page.getByLabel("Search users").fill("staff@example.com");
  await page.getByRole("button", { name: "Search", exact: true }).click();
  await expect(page.getByRole("cell", { name: "admin@example.com" })).toHaveCount(0);
  await page.getByRole("button", { name: "Review staff@example.com" }).click();
  await expect(page.getByLabel("Account email")).toHaveValue("staff@example.com");
  await page.getByLabel("Decision").selectOption("approve");
  await page.getByLabel("Review reason").fill("Confirmed on staff roster");
  await page.getByRole("button", { name: "Save decision" }).click();

  await expect(page.getByText("Faculty access approved for staff@example.com.", { exact: true })).toBeVisible();
  await expect(page.getByRole("cell", { name: "Approved", exact: true })).toBeVisible();
  expect(decisions).toEqual([{
    email: "staff@example.com",
    approved: true,
    reason: "Confirmed on staff roster",
  }]);
});

test("booking waits for one authenticated create response and displays its real reference", async ({
  page,
}) => {
  await signedIn(page);
  const calls = await mockBackend(page);
  await reviewBooking(page);
  const button = page.getByRole("button", {
    name: "Confirm booking",
    exact: true,
  });
  await button.click();
  await expect(
    page.getByRole("button", { name: "Submitting request…" }),
  ).toBeDisabled();
  await expect(
    page.getByRole("heading", { name: "You’re booked. See you on the court." }),
  ).toBeVisible();
  await expect(page.getByText("BOOKING REFERENCE #0125")).toBeVisible();
  const creates = calls.filter(
    (c) => c.method === "POST" && c.path === "/bookings",
  );
  expect(creates).toHaveLength(1);
  expect(creates[0].auth).toBe("Bearer test-only-token");
  expect(creates[0].body).toMatchObject({
    startTime: "10:00",
    endTime: "11:00",
    participantCount: 4,
  });
});
test("conflict never shows confirmation and selecting a backend alternative still submits a new request", async ({
  page,
}) => {
  await signedIn(page);
  const calls = await mockBackend(page, { conflict: true });
  await reviewBooking(page);
  await page
    .getByRole("button", { name: "Confirm booking", exact: true })
    .click();
  await expect(page.getByRole("alert")).toContainText("conflicts");
  await expect(
    page.getByRole("heading", { name: "You’re booked. See you on the court." }),
  ).toHaveCount(0);
  await page.getByRole("button", { name: "Find alternative slots" }).click();
  await page.getByRole("button", { name: "Select alternative" }).click();
  expect(
    calls.filter((c) => c.path === "/bookings" && c.method === "POST"),
  ).toHaveLength(1);
  await page
    .getByRole("button", { name: "Confirm booking", exact: true })
    .click();
  await expect(
    page.getByRole("heading", { name: "You’re booked. See you on the court." }),
  ).toBeVisible();
  expect(
    calls.filter((c) => c.path === "/bookings" && c.method === "POST")[1].body,
  ).toMatchObject({ startTime: "11:00", endTime: "12:00" });
});
test("cancellation requires explicit confirmation and refreshes the persisted status", async ({
  page,
}) => {
  await signedIn(page);
  const calls = await mockBackend(page);
  await page.goto("/bookings");
  await page.getByRole("button", { name: "Cancel booking 125" }).click();
  await expect(page.getByRole("dialog")).toBeVisible();
  expect(calls.filter((c) => c.path.endsWith("/cancel"))).toHaveLength(0);
  await page.getByRole("button", { name: "Confirm cancellation" }).click();
  await expect(page.getByRole("dialog")).toHaveCount(0);
  await expect(page.locator("tbody")).toContainText("Cancelled");
  expect(calls.filter((c) => c.path.endsWith("/cancel"))).toHaveLength(1);
});
test("rescheduling sends the supported newDate and time fields", async ({
  page,
}) => {
  await signedIn(page);
  const calls = await mockBackend(page);
  await page.goto("/bookings");
  await page.getByRole("button", { name: "Reschedule booking 125" }).click();
  await page.getByLabel("New start time").fill("12:00");
  await page.getByLabel("New end time").fill("13:00");
  await page.getByRole("button", { name: "Confirm reschedule" }).click();
  await expect(page.getByRole("dialog")).toHaveCount(0);
  await expect(page.locator("tbody")).toContainText("12:00");
  expect(calls.find((c) => c.path.endsWith("/reschedule"))?.body).toMatchObject(
    { newStartTime: "12:00", newEndTime: "13:00", newDate: tomorrow() },
  );
});
test("override requires advisory eligibility and a second explicit confirmation", async ({
  page,
}) => {
  await signedIn(page, "INSTITUTIONAL_ADMIN");
  const calls = await mockBackend(page);
  await reviewBooking(page, true);
  await expect(
    page.getByRole("button", { name: "Review override impact" }),
  ).toBeDisabled();
  await page
    .getByRole("button", { name: "Check override eligibility" })
    .click();
  await expect(
    page.getByText("1 potentially impacted booking(s)", { exact: false }),
  ).toBeVisible();
  await page.getByRole("button", { name: "Review override impact" }).click();
  expect(
    calls.filter((c) => c.path === "/bookings" && c.method === "POST"),
  ).toHaveLength(0);
  await page.getByRole("button", { name: "Confirm override request" }).click();
  await expect(
    page.getByRole("heading", { name: "You’re booked. See you on the court." }),
  ).toBeVisible();
  expect(
    calls.find((c) => c.path === "/bookings" && c.method === "POST")?.body,
  ).toMatchObject({ overrideRequested: true });
});
test("system administrator sees real report counts and the audit viewer", async ({
  page,
}) => {
  await signedIn(page, "SYSTEM_ADMIN");
  await mockBackend(page);
  await page.goto("/admin/reports");
  await expect(page.getByText("Total bookings", { exact: true })).toBeVisible();
  await expect(page.locator(".stat-card").first()).toContainText("9");
  await page.getByRole("link", { name: "Audit logs", exact: true }).click();
  await expect(page.locator("tbody")).toContainText("Booking Created");
  await expect(page.locator("tbody")).toContainText("#125");
});
test("maintenance reports impacted bookings without claiming to cancel them", async ({
  page,
}) => {
  await signedIn(page, "INSTITUTIONAL_ADMIN");
  await mockBackend(page);
  await page.goto("/admin/maintenance");
  await page
    .getByRole("combobox", { name: "Facility", exact: true })
    .selectOption("3");
  await page.getByLabel("Start date and time").fill(`${tomorrow()}T10:00`);
  await page.getByLabel("End date and time").fill(`${tomorrow()}T11:00`);
  await page
    .getByLabel("Reason", { exact: true })
    .fill("Court surface maintenance");
  await page.getByRole("button", { name: "Review maintenance window" }).click();
  await page
    .getByRole("button", { name: "Confirm maintenance", exact: true })
    .click();
  await expect(
    page.getByRole("heading", { name: "Maintenance #10 scheduled" }),
  ).toBeVisible();
  await expect(
    page.getByText("The overlap list is incomplete.", { exact: false }),
  ).toBeVisible();
  await expect(page.getByText("#125", { exact: true })).toBeVisible();
});
test("mobile navigation works and calendar slots link to unconfirmed booking inputs", async ({
  page,
}) => {
  await page.setViewportSize({ width: 390, height: 844 });
  await signedIn(page);
  await mockBackend(page);
  await page.goto("/");
  await page.getByRole("button", { name: "Open navigation" }).click();
  await page
    .getByRole("dialog")
    .getByRole("link", { name: "Availability calendar" })
    .click();
  await expect(page.getByRole("dialog")).toHaveCount(0);
  await page.getByLabel("Starting date").fill(tomorrow());
  await page.getByRole("button", { name: "Day", exact: true }).click();
  await page
    .getByRole("link", { name: `Book ${tomorrow()} at 10:00`, exact: true })
    .click();
  await expect(page).toHaveURL(/startTime=10:00/);
  await expect(
    page.getByRole("heading", { name: "You’re booked. See you on the court." }),
  ).toHaveCount(0);
  const overflow = await page.evaluate(
    () => document.documentElement.scrollWidth > innerWidth,
  );
  expect(overflow).toBe(false);
});
test("unavailable backend shows an actionable error rather than sample facilities", async ({
  page,
}) => {
  await signedIn(page);
  await mockBackend(page, { offline: true });
  await page.goto("/facilities");
  await expect(page.getByRole("alert")).toContainText(
    "Cannot reach the backend",
  );
  await expect(page.getByRole("button", { name: "Try again" })).toBeVisible();
  await expect(page.locator(".facility-card")).toHaveCount(0);
});
test("401 clears the protected session and returns the user to sign in", async ({
  page,
}) => {
  await signedIn(page);
  await mockBackend(page, { unauthorized: true });
  await page.goto("/bookings");
  await expect(page).toHaveURL(/\/login$/);
  expect(
    await page.evaluate(() => sessionStorage.getItem("campus-sport-session")),
  ).toBeNull();
});
test("desktop and mobile pages have no horizontal overflow or uncaught runtime errors", async ({
  page,
}) => {
  test.setTimeout(120000);
  const errors: string[] = [];
  page.on("pageerror", (e) => errors.push(e.message));
  await signedIn(page, "SYSTEM_ADMIN");
  await mockBackend(page);
  for (const width of [1440, 390]) {
    await page.setViewportSize({ width, height: 1000 });
    for (const path of [
      "/",
      "/facilities",
      "/facilities/3",
      "/bookings",
      "/calendar",
      "/profile",
      "/admin/facilities",
      "/admin/reports",
      "/admin/audit",
    ]) {
      await page.goto(path);
      await expect(page.locator("main h1")).toBeVisible();
      await expect(page.locator(".skeleton")).toHaveCount(0);
      const dimensions = await page.evaluate(() => ({
        scroll: document.documentElement.scrollWidth,
        inner: innerWidth,
        body: document.body.scrollWidth,
      }));
      expect(
        dimensions.scroll <= dimensions.inner,
        "overflow at " +
          width +
          "px on " +
          path +
          " " +
          JSON.stringify(dimensions),
      ).toBe(true);
    }
  }
  await page.setViewportSize({ width: 1440, height: 1100 });
  await page.goto("/");
  await expect(
    page.getByRole("heading", { name: "Welcome back, Aarav." }),
  ).toBeVisible();
  await page.screenshot({
    path: "test-results/dashboard-desktop.png",
    fullPage: true,
  });
  await page.setViewportSize({ width: 390, height: 844 });
  await page.screenshot({
    path: "test-results/dashboard-mobile.png",
    fullPage: true,
  });
  expect(errors).toEqual([]);
});

test("mobile booking table keeps overflow inside its scroll container", async ({
  page,
}) => {
  await page.setViewportSize({ width: 390, height: 844 });
  await signedIn(page);
  await mockBackend(page);
  await page.goto("/bookings");
  await expect(page.locator("tbody tr")).toHaveCount(1);
  expect(
    await page
      .locator(".table-scroll")
      .evaluate((e) => e.scrollWidth > e.clientWidth),
  ).toBe(true);
  expect(
    await page.evaluate(
      () => document.documentElement.scrollWidth <= innerWidth,
    ),
  ).toBe(true);
});

test("administrators can create and edit facilities through supported endpoints", async ({
  page,
}) => {
  await signedIn(page, "INSTITUTIONAL_ADMIN");
  const calls = await mockBackend(page);
  await page.goto("/admin/facilities");
  await page.getByRole("button", { name: "Add facility", exact: true }).click();
  const dialog = page.getByRole("dialog");
  await dialog.getByLabel("Facility name").fill("Practice Court");
  await dialog.getByLabel("Capacity", { exact: true }).fill("6");
  await dialog.getByLabel("Location", { exact: true }).fill("West Sports Hall");
  await dialog
    .getByRole("button", { name: "Create facility", exact: true })
    .click();
  await expect(page.getByRole("dialog")).toHaveCount(0);
  await expect(page.locator("tbody")).toContainText("Practice Court");
  await page.getByRole("button", { name: "Edit Practice Court" }).click();
  await page
    .getByRole("dialog")
    .getByLabel("Capacity", { exact: true })
    .fill("8");
  await page
    .getByRole("button", { name: "Save facility changes", exact: true })
    .click();
  await expect(page.getByRole("dialog")).toHaveCount(0);
  await expect(page.locator("tbody")).toContainText("8");
  expect(
    calls.find((c) => c.method === "POST" && c.path === "/admin/facilities")
      ?.body,
  ).toMatchObject({
    name: "Practice Court",
    capacity: 6,
    openingTime: "06:00",
    closingTime: "22:00",
  });
  expect(
    calls.find((c) => c.method === "PATCH" && c.path === "/admin/facilities/3")
      ?.body,
  ).toMatchObject({ capacity: 8, active: true });
});

test("appearance defaults to light, toggles with the keyboard, and persists across navigation and reloads", async ({
  page,
}) => {
  await page.emulateMedia({ colorScheme: "dark" });
  await page.goto("/login");
  await expect(page.locator("html")).toHaveAttribute("data-theme", "light");
  await page.getByRole("button", { name: "Switch to dark mode" }).focus();
  await page.keyboard.press("Enter");
  await expect(page.locator("html")).toHaveAttribute("data-theme", "dark");
  expect(
    await page.evaluate(() => localStorage.getItem("campus-sport-theme")),
  ).toBe("dark");
  await page
    .getByRole("link", { name: "Create an account", exact: true })
    .click();
  await expect(page.locator("html")).toHaveAttribute("data-theme", "dark");
  await page.reload();
  await expect(
    page.getByRole("button", { name: "Switch to light mode" }),
  ).toBeVisible();
  const other = await page.context().newPage();
  await other.goto("/login");
  await expect(other.locator("html")).toHaveAttribute("data-theme", "dark");
  await page.getByRole("button", { name: "Switch to light mode" }).click();
  await expect(other.locator("html")).toHaveAttribute("data-theme", "light");
  await other.close();
});

test("system appearance responds to device changes and logout preserves the preference", async ({
  page,
}) => {
  await signedIn(page);
  await mockBackend(page);
  await page.emulateMedia({ colorScheme: "light" });
  await page.goto("/profile");
  await page.getByRole("radio", { name: "System", exact: true }).check();
  await page.emulateMedia({ colorScheme: "dark" });
  await expect(page.locator("html")).toHaveAttribute("data-theme", "dark");
  await page.emulateMedia({ colorScheme: "light" });
  await expect(page.locator("html")).toHaveAttribute("data-theme", "light");
  await page.getByRole("radio", { name: "Dark", exact: true }).check();
  await page.emulateMedia({ colorScheme: "light" });
  await expect(page.locator("html")).toHaveAttribute("data-theme", "dark");
  await page.getByRole("button", { name: "Sign out", exact: true }).click();
  await expect(page).toHaveURL(/\/login$/);
  await expect(page.locator("html")).toHaveAttribute("data-theme", "dark");
});

test("saved appearance is applied even before the React application loads", async ({
  page,
}) => {
  await page.addInitScript(() =>
    localStorage.setItem("campus-sport-theme", "dark"),
  );
  await page.route("**/src/main.tsx", (route) => route.abort());
  await page.goto("/login");
  await expect(page.locator("html")).toHaveAttribute("data-theme", "dark");
  expect(await page.locator("html").evaluate((e) => e.style.colorScheme)).toBe(
    "dark",
  );
});

test("dark pages and booking dialogs remain themed and responsive on desktop and mobile", async ({
  page,
}) => {
  test.setTimeout(120000);
  await signedIn(page, "SYSTEM_ADMIN");
  await mockBackend(page);
  await page.addInitScript(() =>
    localStorage.setItem("campus-sport-theme", "dark"),
  );
  const errors: string[] = [];
  page.on("pageerror", (e) => errors.push(e.message));
  for (const width of [1440, 390]) {
    await page.setViewportSize({ width, height: 1000 });
    for (const path of [
      "/",
      "/facilities",
      "/book",
      "/bookings",
      "/calendar",
      "/profile",
      "/admin/facilities",
      "/admin/maintenance",
      "/admin/reports",
      "/admin/audit",
    ]) {
      await page.goto(path);
      await expect(page.locator("main h1")).toBeVisible();
      await expect(page.locator(".skeleton")).toHaveCount(0);
      await expect(page.locator("html")).toHaveAttribute("data-theme", "dark");
      const colors = await page
        .locator(".panel,.filter-bar,.facility-card,.stat-card")
        .evaluateAll((elements) =>
          elements.map((e) => getComputedStyle(e).backgroundColor),
        );
      expect(
        colors.every((c) => c !== "rgb(255, 255, 255)"),
        path,
      ).toBe(true);
      expect(
        await page.evaluate(
          () => document.documentElement.scrollWidth <= innerWidth,
        ),
        path,
      ).toBe(true);
    }
  }
  await page.goto("/bookings");
  await page.getByRole("button", { name: "Cancel booking 125" }).click();
  await expect(page.getByRole("dialog")).toBeVisible();
  expect(
    await page
      .getByRole("dialog")
      .evaluate((e) => getComputedStyle(e).backgroundColor),
  ).toBe("rgb(24, 36, 45)");
  await page.keyboard.press("Escape");
  await expect(page.getByRole("dialog")).toHaveCount(0);
  await page.setViewportSize({ width: 1440, height: 1000 });
  await page.goto("/");
  await expect(page.locator(".skeleton")).toHaveCount(0);
  await page.screenshot({
    path: "test-results/dashboard-dark-desktop.png",
    fullPage: true,
  });
  await page.setViewportSize({ width: 390, height: 844 });
  await page.screenshot({
    path: "test-results/dashboard-dark-mobile.png",
    fullPage: true,
  });
  await page.setViewportSize({ width: 1440, height: 1000 });
  await page.goto("/admin/reports");
  await expect(page.locator(".recharts-wrapper")).toBeVisible();
  await page.screenshot({
    path: "test-results/reports-dark.png",
    fullPage: true,
  });
  expect(errors).toEqual([]);
});

test("faculty can explicitly request a student override without receiving administrator navigation", async ({
  page,
}) => {
  await signedIn(page, "FACULTY_STAFF");
  const calls = await mockBackend(page, { bookedSlotForOverride: true });
  await page.goto("/calendar?facilityId=3&date=" + tomorrow());
  await expect(page.getByRole("link", { name: "Review override for " + tomorrow() + " at 12:00" })).toHaveCount(0);
  await page.getByRole("link", { name: "Review override for " + tomorrow() + " at 10:00" }).click();
  const next = page.getByRole("button", { name: "Continue", exact: true });
  await next.click();
  await next.click();
  await expect(page.getByLabel("Start time")).toHaveValue("10:00");
  await expect(page.getByRole("button", { name: /10:30 to 11:00/ })).toBeVisible();
  await next.click();
  await expect(
    page.getByRole("link", { name: "Facility management", exact: true }),
  ).toHaveCount(0);
  const toggle = page.getByRole("checkbox", {
    name: "Request faculty priority override",
    exact: true,
  });
  await expect(toggle).toBeChecked();
  await page
    .getByLabel("Required justification")
    .fill(
      "Scheduled faculty training requires this student court reservation.",
    );
  await page.getByRole("button", { name: "Continue", exact: true }).click();
  await expect(
    page.getByRole("button", { name: "Review override impact" }),
  ).toBeDisabled();
  await page
    .getByRole("button", { name: "Check override eligibility" })
    .click();
  await page.getByRole("button", { name: "Review override impact" }).click();
  expect(
    calls.filter((c) => c.method === "POST" && c.path === "/bookings"),
  ).toHaveLength(0);
  await page.getByRole("button", { name: "Confirm override request" }).click();
  await expect(
    page.getByRole("heading", { name: "You’re booked. See you on the court." }),
  ).toBeVisible();
  expect(
    calls.find((c) => c.method === "POST" && c.path === "/bookings")?.body,
  ).toMatchObject({ category: "FACULTY_STAFF", overrideRequested: true });
  await expect(
    page.getByText("Faculty Staff", { exact: true }).first(),
  ).toBeVisible();
});

test("faculty override selection is cleared when switching away from the Faculty Staff category", async ({
  page,
}) => {
  await signedIn(page, "FACULTY_STAFF");
  await mockBackend(page);
  await reviewBooking(page);
  await page.getByRole("button", { name: "Back", exact: true }).click();
  await page
    .getByRole("checkbox", {
      name: "Request faculty priority override",
      exact: true,
    })
    .check();
  await page
    .getByLabel("Required justification")
    .fill("Faculty practice needs this court at the requested time.");
  await page
    .getByRole("combobox", { name: "Booking category", exact: true })
    .selectOption("STUDENT");
  await expect(
    page.getByRole("checkbox", {
      name: "Request faculty priority override",
      exact: true,
    }),
  ).toHaveCount(0);
  await page.getByRole("button", { name: "Continue", exact: true }).click();
  await expect(
    page.getByRole("button", { name: "Confirm booking", exact: true }),
  ).toBeVisible();
});

test("occupied slot records a waitlisted request and shows it without confirmed messaging", async ({ page }) => {
  await signedIn(page);
  await mockBackend(page);
  await page.route("**/api/v1/bookings", async (route) => {
    if (route.request().method() !== "POST") return route.fallback();
    return route.fulfill({ status: 201, json: { success: true, data: { booking: { ...makeBooking(), status: "WAITLISTED" }, displacedBookingIds: [] } } });
  });
  await reviewBooking(page);
  await page.getByRole("button", { name: "Confirm booking", exact: true }).click();
  await expect(page.getByRole("heading", { name: "You have joined the waitlist." })).toBeVisible();
  await expect(page.getByText("Waitlisted", { exact: true })).toBeVisible();
});