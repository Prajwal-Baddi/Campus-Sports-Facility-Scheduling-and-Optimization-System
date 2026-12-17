import { createContext, useContext, useEffect, useState } from "react";
import type { ReactNode } from "react";
import { useQueryClient } from "@tanstack/react-query";
import { AUTH_EXPIRED, sessionStore } from "../api/client";
import { authApi } from "../api/authApi";
import type { Session } from "../types";
interface Auth {
  session: Session | null;
  signIn: (session: Session) => void;
  logout: () => void;
}
const AuthContext = createContext<Auth | null>(null);
export function AuthProvider({ children }: { children: ReactNode }) {
  const [session, setSession] = useState(sessionStore.read);
  const cache = useQueryClient();
  const logout = () => {
    sessionStore.clear();
    setSession(null);
    cache.clear();
  };
  useEffect(() => {
    const expired = () => {
      sessionStore.clear();
      setSession(null);
      cache.clear();
    };
    window.addEventListener(AUTH_EXPIRED, expired);
    const delay = session ? Date.parse(session.expiresAt) - Date.now() : 0;
    const timer = session
      ? window.setTimeout(expired, Math.max(0, Math.min(delay, 2147483647)))
      : undefined;
    return () => {
      window.removeEventListener(AUTH_EXPIRED, expired);
      clearTimeout(timer);
    };
  }, [session, cache]);
  const token = session?.token;
  useEffect(() => {
    if (!token) return;
    let active = true;
    const refreshRole = async () => {
      try {
        const user = await authApi.currentUser();
        const stored = sessionStore.read();
        if (active && stored?.token === token && stored.user.role !== user.role) {
          const next = { ...stored, user };
          sessionStore.save(next);
          setSession(next);
          void cache.invalidateQueries();
        }
      } catch {
        // Keep the current display when the account endpoint is temporarily unavailable.
      }
    };
    void refreshRole();
    window.addEventListener("focus", refreshRole);
    return () => {
      active = false;
      window.removeEventListener("focus", refreshRole);
    };
  }, [token, cache]);
  return (
    <AuthContext.Provider
      value={{
        session,
        signIn: (next) => {
          cache.clear();
          sessionStore.save(next);
          setSession(next);
        },
        logout,
      }}
    >
      {children}
    </AuthContext.Provider>
  );
}
export function useAuth() {
  const value = useContext(AuthContext);
  if (!value) throw new Error("AuthProvider missing");
  return value;
}
