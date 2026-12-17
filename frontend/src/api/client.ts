import axios from "axios";
import type { ApiEnvelope, Session } from "../types";
const KEY = "campus-sport-session";
export const AUTH_EXPIRED = "campus-auth-expired";
export const sessionStore = {
  read(): Session | null {
    try {
      const value = JSON.parse(
        sessionStorage.getItem(KEY) || "null",
      ) as Session | null;
      return value?.token &&
        value.user?.id &&
        Date.parse(value.expiresAt) > Date.now()
        ? value
        : null;
    } catch {
      return null;
    }
  },
  save(session: Session) {
    sessionStorage.setItem(KEY, JSON.stringify(session));
  },
  clear() {
    sessionStorage.removeItem(KEY);
  },
};
export class ApiError extends Error {
  status: number;
  code: string;
  violations: { field: string; message: string }[];
  constructor(
    message: string,
    status = 0,
    code = "NETWORK_ERROR",
    violations: { field: string; message: string }[] = [],
  ) {
    super(message);
    this.name = "ApiError";
    this.status = status;
    this.code = code;
    this.violations = violations;
  }
}
const fallback: Record<number, string> = {
  400: "Check the information you entered.",
  401: "Your session has expired. Please sign in again.",
  403: "You do not have permission to perform this action.",
  404: "This resource is no longer available.",
  409: "The slot or record has changed. Refresh and try again.",
  422: "This request does not meet the booking rules.",
  500: "Something went wrong on the server. Please try again.",
  503: "The facility is temporarily busy. Please try again shortly.",
};
export const client = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || "/api/v1",
  timeout: 20000,
  headers: { "Content-Type": "application/json" },
});
const publicAuthPaths = new Set([
  "/auth/login",
  "/auth/register",
  "/auth/verify-email",
]);
client.interceptors.request.use((config) => {
  if (!publicAuthPaths.has(config.url ?? "")) {
    const session = sessionStore.read();
    if (session) config.headers.Authorization = `Bearer ${session.token}`;
  }
  return config;
});
client.interceptors.response.use(
  (response) => response,
  (error) => {
    const status = error.response?.status || 0;
    const payload = error.response?.data?.error;
    if (status === 401 && !publicAuthPaths.has(error.config?.url ?? "")) {
      sessionStore.clear();
      window.dispatchEvent(new Event(AUTH_EXPIRED));
    }
    return Promise.reject(
      new ApiError(
        payload?.message ||
          fallback[status] ||
          "Cannot reach the backend. Check your connection and try again.",
        status,
        payload?.code,
        payload?.violations,
      ),
    );
  },
);
export function unwrap<T>(envelope: ApiEnvelope<T>): T {
  if (!envelope.success || envelope.data === undefined)
    throw new ApiError(
      envelope.error?.message || "The server returned an unexpected response.",
      500,
      envelope.error?.code,
      envelope.error?.violations,
    );
  return envelope.data;
}
export async function get<T>(url: string, params?: object) {
  return unwrap((await client.get<ApiEnvelope<T>>(url, { params })).data);
}
export async function post<T>(url: string, body: unknown) {
  return unwrap((await client.post<ApiEnvelope<T>>(url, body)).data);
}
export async function patch<T>(url: string, body: unknown) {
  return unwrap((await client.patch<ApiEnvelope<T>>(url, body)).data);
}
