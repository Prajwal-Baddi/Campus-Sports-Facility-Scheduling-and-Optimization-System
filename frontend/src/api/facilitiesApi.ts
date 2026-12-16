import { get } from "./client";
import type { Facility, Page, Params, Availability } from "../types";
export const facilitiesApi = {
  list: (params: Params = {}) => get<Page<Facility>>("/facilities", params),
  get: (id: number) => get<Facility>(`/facilities/${id}`),
  availability: (id: number, date: string) =>
    get<Page<Availability>>("/facilities/availability", {
      facilityId: id,
      date,
    }),
};
