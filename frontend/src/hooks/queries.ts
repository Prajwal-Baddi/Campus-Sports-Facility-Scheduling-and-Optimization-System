import { useQuery, useQueryClient } from "@tanstack/react-query";
import { facilitiesApi } from "../api/facilitiesApi";
import { bookingsApi } from "../api/bookingsApi";
import type { Params } from "../types";
export const useFacilities = (params: Params = {}) =>
  useQuery({
    queryKey: ["facilities", params],
    queryFn: () => facilitiesApi.list(params),
  });
export const useFacility = (id: number) =>
  useQuery({
    queryKey: ["facility", id],
    queryFn: () => facilitiesApi.get(id),
    enabled: Number.isFinite(id) && id > 0,
  });
export const useAvailability = (id: number, date: string) =>
  useQuery({
    queryKey: ["availability", id, date],
    queryFn: () => facilitiesApi.availability(id, date),
    enabled: id > 0 && !!date,
  });
export const useBookings = (params: Params = {}, admin = false) =>
  useQuery({
    queryKey: ["bookings", admin ? "all" : "mine", params],
    queryFn: () => (admin ? bookingsApi.all(params) : bookingsApi.mine(params)),
  });
export function useRefreshScheduling() {
  const client = useQueryClient();
  return () =>
    Promise.all(
      [
        "bookings",
        "availability",
        "report",
        "facilities",
        "facility",
        "audit",
      ].map((key) => client.invalidateQueries({ queryKey: [key] })),
    );
}
