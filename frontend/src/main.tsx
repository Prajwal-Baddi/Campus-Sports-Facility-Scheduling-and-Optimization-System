import React, { Suspense, lazy } from "react";
import ReactDOM from "react-dom/client";
import {
  BrowserRouter,
  Navigate,
  Outlet,
  Route,
  Routes,
  useLocation,
} from "react-router-dom";
import { QueryClient, QueryClientProvider } from "@tanstack/react-query";
import "@fontsource/inter/400.css";
import "@fontsource/inter/500.css";
import "@fontsource/inter/600.css";
import "@fontsource/inter/700.css";
import "./styles/index.css";
import "./styles/theme.css";
import { ThemeProvider } from "./context/ThemeContext";
import { AuthProvider, useAuth } from "./context/AuthContext";
import { ToastProvider } from "./context/ToastContext";
import Layout from "./components/Layout";
import { Empty, Skeleton } from "./components/Common";
import { isAdmin } from "./utils/domain";
const AuthPage = lazy(() => import("./pages/AuthPage"));
const Dashboard = lazy(() => import("./pages/Dashboard"));
const Facilities = lazy(() => import("./pages/Facilities"));
const FacilityDetail = lazy(() => import("./pages/FacilityDetail"));
const Book = lazy(() => import("./pages/Book"));
const Bookings = lazy(() => import("./pages/Bookings"));
const Calendar = lazy(() => import("./pages/Calendar"));
const Profile = lazy(() => import("./pages/Profile"));
const VerifyEmail = lazy(() => import("./pages/VerifyEmail"));
const FacultyAccess = lazy(() => import("./pages/FacultyAccess"));
const AdminFacilities = lazy(() => import("./pages/AdminFacilities"));
const Maintenance = lazy(() => import("./pages/Maintenance"));
const Reports = lazy(() => import("./pages/Reports"));
const AuditLogs = lazy(() => import("./pages/AuditLogs"));
const cache = new QueryClient({
  defaultOptions: {
    queries: { staleTime: 30000, retry: false, refetchOnWindowFocus: true },
    mutations: { retry: false },
  },
});
function Protected({
  admin = false,
  system = false,
}: {
  admin?: boolean;
  system?: boolean;
}) {
  const { session } = useAuth();
  const location = useLocation();
  if (!session)
    return (
      <Navigate
        to="/login"
        state={{ from: location.pathname + location.search }}
        replace
      />
    );
  if (
    (admin && !isAdmin(session.user.role)) ||
    (system && session.user.role !== "SYSTEM_ADMIN")
  )
    return (
      <Empty title="This page needs administrator access">
        Your account does not have access to this area.
      </Empty>
    );
  return <Outlet />;
}
class ErrorBoundary extends React.Component<
  { children: React.ReactNode },
  { failed: boolean }
> {
  state = { failed: false };
  static getDerivedStateFromError() {
    return { failed: true };
  }
  render() {
    return this.state.failed ? (
      <div className="fatal-error">
        <h1>Something interrupted this page</h1>
        <p>Reload to try again. Your saved bookings are safe.</p>
        <button
          className="button primary"
          onClick={() => window.location.reload()}
        >
          Reload page
        </button>
      </div>
    ) : (
      this.props.children
    );
  }
}
function App() {
  return (
    <ErrorBoundary>
      <ThemeProvider>
        <QueryClientProvider client={cache}>
          <AuthProvider>
            <ToastProvider>
              <BrowserRouter>
                <Suspense
                  fallback={
                    <div className="page-loading">
                      <Skeleton />
                    </div>
                  }
                >
                  <Routes>
                    <Route path="/login" element={<AuthPage />} />
                    <Route path="/register" element={<AuthPage register />} />
                    <Route path="/verify-email" element={<VerifyEmail />} />
                    <Route element={<Protected />}>
                      <Route element={<Layout />}>
                        <Route index element={<Dashboard />} />
                        <Route path="facilities" element={<Facilities />} />
                        <Route
                          path="facilities/:id"
                          element={<FacilityDetail />}
                        />
                        <Route path="book" element={<Book />} />
                        <Route path="bookings" element={<Bookings />} />
                        <Route path="calendar" element={<Calendar />} />
                        <Route path="profile" element={<Profile />} />
                        <Route element={<Protected admin />}>
                          <Route
                            path="admin/facilities"
                            element={<AdminFacilities />}
                          />
                          <Route
                            path="admin/maintenance"
                            element={<Maintenance />}
                          />
                          <Route
                            path="admin/bookings"
                            element={<Bookings admin />}
                          />
                        </Route>
                        <Route element={<Protected system />}>
                          <Route path="admin/reports" element={<Reports />} />
                          <Route path="admin/audit" element={<AuditLogs />} />
                          <Route path="admin/faculty-access" element={<FacultyAccess />} />
                        </Route>
                        <Route
                          path="*"
                          element={
                            <Empty
                              title="Page not found"
                              action={<a href="/">Back to dashboard</a>}
                            >
                              This page may have moved.
                            </Empty>
                          }
                        />
                      </Route>
                    </Route>
                  </Routes>
                </Suspense>
              </BrowserRouter>
            </ToastProvider>
          </AuthProvider>
        </QueryClientProvider>
      </ThemeProvider>
    </ErrorBoundary>
  );
}
ReactDOM.createRoot(document.getElementById("root")!).render(
  <React.StrictMode>
    <App />
  </React.StrictMode>,
);
