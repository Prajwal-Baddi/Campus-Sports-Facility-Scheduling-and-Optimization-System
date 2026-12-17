import { get, post } from "./client";
import type { Session, User } from "../types";
export const authApi = {
  currentUser: () => get<User>("/auth/me"),
  emailPriorityStatus: () => get<boolean>("/email-verification"),
  requestVerification: () => post<boolean>("/email-verification/request", {}),
  confirmVerification: (token: string) =>
    post<boolean>("/auth/verify-email", { token }),
  login: (email: string, password: string) =>
    post<Session>("/auth/login", { email, password }),
  register: (body: {
    name: string;
    email: string;
    password: string;
  }) => post<User>("/auth/register", body),
};
