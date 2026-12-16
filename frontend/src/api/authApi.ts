import { post } from "./client";
import type { Session, User, Role } from "../types";
export const authApi = {
  login: (email: string, password: string) =>
    post<Session>("/auth/login", { email, password }),
  register: (body: {
    name: string;
    email: string;
    password: string;
    role: Role;
  }) => post<User>("/auth/register", body),
};
