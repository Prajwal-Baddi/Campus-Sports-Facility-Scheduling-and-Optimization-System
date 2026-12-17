import { get, post, patch } from "./client";
import type {
  Audit,
  Facility,
  FacilityInput,
  FacultyAccess,
  Maintenance,
  MaintenanceInput,
  Page,
  Params,
  Performance,
} from "../types";
export const adminApi = {
  facultyAccess: (page: number, search: string) =>
    get<Page<FacultyAccess>>("/admin/faculty-access", { page, size: 15, search: search || undefined }),
  decideFacultyAccess: (body: { email: string; approved: boolean; reason: string }) =>
    patch<FacultyAccess>("/admin/faculty-access", body),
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
