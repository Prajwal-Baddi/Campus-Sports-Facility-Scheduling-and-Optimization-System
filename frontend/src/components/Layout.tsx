import { ThemeToggle } from "./ThemeToggle";
import { useEffect, useState } from "react";
import { Link, NavLink, Outlet, useLocation } from "react-router-dom";
import {
  LayoutDashboard,
  Compass,
  CalendarPlus,
  CalendarDays,
  ClipboardList,
  Settings,
  Building2,
  Wrench,
  ChartNoAxesCombined,
  ScrollText,
  PanelLeftClose,
  PanelLeftOpen,
  Menu,
  LogOut,
  ChevronDown,
  X,
  ShieldCheck,
} from "lucide-react";
import { useAuth } from "../context/AuthContext";
import { isAdmin, label, today, formatDate } from "../utils/domain";
import { Modal } from "./Common";
const primary = [
  { to: "/", title: "Dashboard", icon: LayoutDashboard },
  { to: "/facilities", title: "Explore facilities", icon: Compass },
  { to: "/book", title: "Book a facility", icon: CalendarPlus },
  { to: "/bookings", title: "My bookings", icon: ClipboardList },
  { to: "/calendar", title: "Availability calendar", icon: CalendarDays },
];
const admin = [
  { to: "/admin/bookings", title: "All bookings", icon: ClipboardList },
  { to: "/admin/facilities", title: "Facility management", icon: Building2 },
  { to: "/admin/maintenance", title: "Maintenance", icon: Wrench },
];
export function Brand() {
  return (
    <Link to="/" className="brand">
      <span className="brand-mark">
        <svg viewBox="0 0 32 32" aria-hidden="true">
          <path d="M5 7h22v18H5zM16 7v18" />
          <circle cx="16" cy="16" r="6" />
        </svg>
      </span>
      <span>
        campus<span className="brand-light">sport</span>
        <small>UNIVERSITY ATHLETICS</small>
      </span>
    </Link>
  );
}
export default function Layout() {
  const { session, logout } = useAuth();
  const user = session!.user;
  const [collapsed, setCollapsed] = useState(false);
  const [mobile, setMobile] = useState(false);
  const location = useLocation();
  useEffect(() => setMobile(false), [location.pathname]);
  const entries = [
    ...primary,
    ...(isAdmin(user.role) ? admin : []),
    ...(user.role === "SYSTEM_ADMIN"
      ? [
          { to: "/admin/reports", title: "Reports", icon: ChartNoAxesCombined },
          { to: "/admin/faculty-access", title: "Faculty access", icon: ShieldCheck },
          { to: "/admin/audit", title: "Audit logs", icon: ScrollText },
        ]
      : []),
    { to: "/profile", title: "Profile & settings", icon: Settings },
  ];
  const current = [...entries]
    .reverse()
    .find((e) =>
      e.to === "/"
        ? location.pathname === "/"
        : location.pathname.startsWith(e.to),
    );
  const nav = (
    <>
      <div className="sidebar-top">
        <Brand />
      </div>
      <div className="campus-label">YOUR WORKSPACE</div>
      <nav aria-label="Main navigation">
        {entries.map((e, i) => (
          <div key={e.to}>
            {i === primary.length && isAdmin(user.role) && (
              <div className="nav-divider">
                <span>ADMINISTRATION</span>
              </div>
            )}
            <NavLink
              to={e.to}
              end={e.to === "/" || e.to === "/facilities"}
              title={collapsed ? e.title : undefined}
            >
              <e.icon size={20} />
              <span>{e.title}</span>
              {e.to === "/book" && <small>NEW</small>}
            </NavLink>
          </div>
        ))}
      </nav>
      <div className="sidebar-bottom">
        <span className="sidebar-note">
          <ShieldCheck size={19} />
          <span>
            Make room for play.<small>One campus. Every sport.</small>
          </span>
        </span>
        <button
          className="collapse-control"
          onClick={() => setCollapsed((v) => !v)}
          aria-label={collapsed ? "Expand sidebar" : "Collapse sidebar"}
        >
          {collapsed ? (
            <PanelLeftOpen size={20} />
          ) : (
            <>
              <PanelLeftClose size={20} />
              <span>Collapse sidebar</span>
            </>
          )}
        </button>
      </div>
    </>
  );
  return (
    <div className={`app-shell ${collapsed ? "collapsed" : ""}`}>
      <a className="skip-link" href="#main-content">
        Skip to content
      </a>
      <aside className="sidebar">{nav}</aside>
      {mobile && (
        <Modal title="Navigation" onClose={() => setMobile(false)}>
          <div className="mobile-nav">{nav}</div>
        </Modal>
      )}
      <div className="workspace">
        <header className="topbar">
          <div className="topbar-title">
            <button
              className="icon-button mobile-menu"
              aria-label="Open navigation"
              onClick={() => setMobile(true)}
            >
              <Menu size={22} />
            </button>
            <span>Workspace</span>
            <span className="breadcrumb-separator">/</span>
            <strong>{current?.title || "Facility details"}</strong>
          </div>
          <div className="topbar-right">
            <ThemeToggle />
            <span className="today-label">
              <CalendarDays size={16} />
              {formatDate(today(), true)}
            </span>
            <div className="topbar-divider" />
            <details className="profile-menu">
              <summary>
                <span className="avatar">
                  {user.name
                    .split(" ")
                    .map((s) => s[0])
                    .slice(0, 2)
                    .join("")}
                </span>
                <span className="profile-copy">
                  <strong>{user.name}</strong>
                  <small>{label(user.role)}</small>
                </span>
                <ChevronDown size={16} />
              </summary>
              <div className="dropdown">
                <Link
                  to="/profile"
                  onClick={(e) =>
                    e.currentTarget.closest("details")?.removeAttribute("open")
                  }
                >
                  <Settings size={16} />
                  Profile & settings
                </Link>
                <button onClick={logout}>
                  <LogOut size={16} />
                  Sign out
                </button>
              </div>
            </details>
          </div>
        </header>
        <main id="main-content">
          <Outlet />
        </main>
        <footer className="app-footer">
          <span>Campus Sport · University athletics</span>
          <span>More time on the court.</span>
        </footer>
      </div>
    </div>
  );
}
