import { get, post, patch } from "./client";
import type {
  Audit,
  Facility,
  FacilityInput,
  Maintenance,
  MaintenanceInput,
  Page,
  Params,
  Performance,
} from "../types";
export const adminApi = {
  createFacility: (body: FacilityInput) =>
    post<Facility>("/admin/facilities", body),
  updateFacility: (
    id: number,
    body: Partial<FacilityInput> & { active?: boolean },
  ) => patch<Facility>(`/admin/facilities/${id}`, body),
  maintenance: (id: number, body: MaintenanceInput) =>
    post<Maintenance>(`/admin/facilities/${id}/maintenance`, body),
  report: (params: Params = {}) =>
    get<Performance>("/admin/performance", params),
  audits: (params: Params = {}) =>
    get<Page<Audit>>("/admin/audit-logs", params),
};
