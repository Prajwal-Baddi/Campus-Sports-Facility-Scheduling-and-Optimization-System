import { ThemeSettings } from "../components/ThemeSettings";
import { ShieldCheck, LogOut, UserRound } from "lucide-react";
import { useAuth } from "../context/AuthContext";
import { label, formatInstant, zone } from "../utils/domain";
import { Notice, PageHeading } from "../components/Common";
export default function Profile() {
  const { session, logout } = useAuth();
  const u = session!.user;
  return (
    <>
      <PageHeading
        eyebrow="YOUR WORKSPACE"
        title="Profile & settings"
        description="Your account details and session information."
      />
      <div className="profile-grid">
        <section className="panel">
          <div className="profile-card-heading">
            <span className="avatar large-avatar">
              <UserRound size={30} />
            </span>
            <div>
              <h2>{u.name}</h2>
              <p>{u.email}</p>
            </div>
          </div>
          <dl className="detail-list">
            <div>
              <dt>Account reference</dt>
              <dd>#{u.id}</dd>
            </div>
            <div>
              <dt>Role</dt>
              <dd>{label(u.role)}</dd>
            </div>
            <div>
              <dt>Status</dt>
              <dd>{u.active ? "Active" : "Inactive"}</dd>
            </div>
            <div>
              <dt>Member since</dt>
              <dd>{formatInstant(u.createdAt)}</dd>
            </div>
          </dl>
          <Notice>
            Profile editing and password changes are not available in the
            current API. Contact your campus administrator for account changes.
          </Notice>
        </section>
        <section className="panel">
          <h2>
            <ShieldCheck size={20} />
            Your session
          </h2>
          <p>
            Your sign-in is stored for this browser tab session. Signing out
            clears it and your cached account data.
          </p>
          <dl className="detail-list">
            <div>
              <dt>Session expires</dt>
              <dd>{formatInstant(session!.expiresAt)}</dd>
            </div>
            <div>
              <dt>Campus time zone</dt>
              <dd>{zone}</dd>
            </div>
          </dl>
          <button className="button secondary" onClick={logout}>
            <LogOut size={17} />
            Sign out
          </button>
        </section>
      </div>
      <ThemeSettings />
    </>
  );
}
