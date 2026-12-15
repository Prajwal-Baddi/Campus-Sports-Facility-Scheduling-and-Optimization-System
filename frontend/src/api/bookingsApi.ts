import { get, post, patch } from "./client";
import type {
  Booking,
  BookingInput,
  BookingResult,
  Page,
  Params,
  RescheduleInput,
} from "../types";
export const bookingsApi = {
  mine: (params: Params = {}) => get<Page<Booking>>("/bookings/my", params),
  all: (params: Params = {}) => get<Page<Booking>>("/bookings", params),
  get: (id: number) => get<Booking>(`/bookings/${id}`),
  create: (body: BookingInput) => post<BookingResult>("/bookings", body),
  cancel: (id: number, reason: string) =>
    patch<Booking>(`/bookings/${id}/cancel`, { reason }),
  reschedule: (id: number, body: RescheduleInput) =>
    patch<Booking>(`/bookings/${id}/reschedule`, body),
};
