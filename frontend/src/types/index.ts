export type Role =
  "STUDENT" | "OTHERS" | "FACULTY_STAFF" | "INSTITUTIONAL_ADMIN" | "SYSTEM_ADMIN";
export type Sport =
  "FOOTBALL" | "CRICKET" | "BADMINTON" | "BASKETBALL" | "TABLE_TENNIS";
export type Category =
  "STUDENT" | "FACULTY_STAFF" | "INSTITUTIONAL_EVENT" | "OTHERS";
export type BookingStatus =
  "WAITLISTED" | "CONFIRMED" | "CANCELLED" | "DISPLACED" | "COMPLETED" | "NO_SHOW";
export interface FacultyAccess {
  id: number;
  name: string;
  email: string;
  assignedRole: Role;
  effectiveRole: Role;
  approved: boolean;
  active: boolean;
}

export interface User {
  id: number;
  name: string;
  email: string;
  role: Role;
  active: boolean;
  createdAt: string;
}
export interface Session {
  token: string;
  tokenType: string;
  expiresAt: string;
  user: User;
}
export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
  first: boolean;
  last: boolean;
}
export interface ApiEnvelope<T> {
  success: boolean;
  data?: T;
  error?: {
    code: string;
    message: string;
    path?: string;
    violations?: { field: string; message: string }[];
  };
  timestamp: string;
}
export interface Facility {
  id: number;
  name: string;
  sportType: Sport;
  location: string;
  capacity: number;
  openingTime: string;
  closingTime: string;
  active: boolean;
  restrictions?: string;
  createdAt: string;
  updatedAt: string;
}
export interface Window {
  startTime: string;
  endTime: string;
}
export interface Availability {
  facilityId: number;
  facilityName: string;
  sportType: Sport;
  location: string;
  date: string;
  openingTime: string;
  closingTime: string;
  bookable: boolean;
  freeWindows: Window[];
  overrideWindows?: Window[];
}
export interface Booking {
  id: number;
  userId: number;
  facilityId: number;
  facilityName: string;
  bookingDate: string;
  startTime: string;
  endTime: string;
  participantCount: number;
  category: Category;
  status: BookingStatus;
  priorityWeight: number;
  policyReference: string;
  purpose?: string;
  statusReason?: string;
  createdAt: string;
  updatedAt: string;
}
export interface BookingInput {
  facilityId: number;
  date: string;
  startTime: string;
  endTime: string;
  participantCount: number;
  category: Category;
  purpose?: string;
  overrideRequested?: boolean;
  overrideReason?: string;
}
export interface BookingResult {
  booking: Booking;
  displacedBookingIds: number[];
}
export interface RescheduleInput {
  newDate: string;
  newStartTime: string;
  newEndTime: string;
  reason?: string;
}
export interface Alternative {
  rank: number;
  facilityId: number;
  facilityName: string;
  location: string;
  capacity: number;
  restrictions?: string;
  date: string;
  startTime: string;
  endTime: string;
  sameFacility: boolean;
  startShiftMinutes: number;
  score: number;
}
export interface Decision {
  outcome: "ALLOCATE" | "ALLOCATE_WITH_OVERRIDE" | "REJECT";
  requestWeight: number;
  policyReference?: string;
  displacedBookingIds: number[];
  rejectionReasons: { code: string; message: string }[];
}
export interface AlternativesResult {
  requestedSlotAvailable: boolean;
  requestedDecision: Decision;
  alternatives: Alternative[];
}
export interface MaintenanceInput {
  startDateTime: string;
  endDateTime: string;
  reason: string;
}
export interface Maintenance {
  id: number;
  facilityId: number;
  startDateTime: string;
  endDateTime: string;
  reason: string;
  createdAt: string;
  overlappingConfirmedBookingIds: number[];
  overlapListComplete: boolean;
}
export type FacilityInput = Pick<
  Facility,
  | "name"
  | "sportType"
  | "location"
  | "capacity"
  | "openingTime"
  | "closingTime"
  | "restrictions"
>;
export interface Audit {
  id: number;
  actorId?: number;
  actorName?: string;
  action: string;
  entityType: string;
  entityId: number;
  reason?: string;
  metadata?: string;
  occurredAt: string;
}
export interface Performance {
  generatedAt: string;
  metricsScope: string;
  fromDate: string;
  toDate: string;
  bookingsByStatus: { status: BookingStatus; bookingCount: number }[];
  confirmedBookingsByFacility: {
    facilityId: number;
    facilityName: string;
    bookingCount: number;
  }[];
  confirmedBookingsByCategory: { category: Category; bookingCount: number }[];
  operations: {
    operation: string;
    succeeded: number;
    failed: number;
    retriedAttempts: number;
    exhausted: number;
    executions: number;
    meanMillis: number;
    maxMillis: number;
    totalMillis: number;
  }[];
}
export type Params = Record<string, string | number | boolean | undefined>;
