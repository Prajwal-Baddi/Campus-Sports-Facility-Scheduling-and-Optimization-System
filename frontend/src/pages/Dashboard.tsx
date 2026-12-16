import { Link } from "react-router-dom";
import {
  CalendarPlus,
  CalendarCheck2,
  Building2,
  Trophy,
  Clock3,
  MapPin,
  Sparkles,
  CircleCheck,
} from "lucide-react";
import { useAuth } from "../context/AuthContext";
import { useBookings, useFacilities, useAvailability } from "../hooks/queries";
import {
  addDays,
  campusNow,
  formatDate,
  label,
  time,
  today,
} from "../utils/domain";
import {
  Empty,
  ErrorPanel,
  PageHeading,
  Skeleton,
  Status,
} from "../components/Common";
import { FacilityCard } from "../components/FacilityCard";
import { SportArt } from "../components/SportArt";
export default function Dashboard() {
  const { session } = useAuth();
  const upcoming = useBookings({
    status: "CONFIRMED",
    fromDate: today(),
    size: 100,
    sort: "date",
    direction: "asc",
  });
  const completed = useBookings({ status: "COMPLETED", size: 1 });
  const recent = useBookings({ size: 4, sort: "createdAt", direction: "desc" });
  const facilities = useFacilities({ active: true, size: 3 });
  const first = facilities.data?.content[0];
  const availability = useAvailability(first?.id || 0, today());
  const next =
    upcoming.data?.content
      .filter((b) => `${b.bookingDate}T${time(b.startTime)}:00` >= campusNow())
      .slice(0, 3) || [];
  return (
    <>
      <PageHeading
        eyebrow="YOUR CAMPUS, IN MOTION"
        title={`Welcome back, ${session!.user.name.split(" ")[0]}.`}
        description="A little movement makes a good day better. What’s your next game?"
        action={
          <Link className="button primary" to="/book">
            <CalendarPlus size={18} />
            Book a facility
          </Link>
        }
      />
      <section className="hero-banner">
        <div>
          <span className="hero-kicker">
            <span />
            FIND YOUR NEXT GAME
          </span>
          <h2>
            Make time for
            <br />a little more play.
          </h2>
          <p>
            Your favourite spaces. Your kind of sport.
            <br />A spot on campus is waiting for you.
          </p>
          <Link className="button lime" to="/facilities">
            Explore facilities
          </Link>
        </div>
        <SportArt sport="BADMINTON" large />
        <span className="hero-caption">SHOW UP. PLAY ON.</span>
      </section>
      <div className="stats-grid">
        {[
          {
            icon: CalendarCheck2,
            title: "Confirmed reservations",
            query: upcoming,
            value: upcoming.data?.totalElements,
            note: "From today onward",
          },
          {
            icon: Building2,
            title: "Campus facilities",
            query: facilities,
            value: facilities.data?.totalElements,
            note: "Active sports spaces",
          },
          {
            icon: Trophy,
            title: "Completed bookings",
            query: completed,
            value: completed.data?.totalElements,
            note: "Recorded as completed",
          },
        ].map((item) => (
          <section className="stat-card" key={item.title}>
            <div className="stat-top">
              <span>{item.title}</span>
              <item.icon size={20} />
            </div>
            {item.query.isPending ? (
              <span className="stat-skeleton" />
            ) : item.query.error ? (
              <span className="stat-unavailable">Unavailable</span>
            ) : (
              <strong>{item.value}</strong>
            )}
            <small>{item.note}</small>
          </section>
        ))}
      </div>
      <div className="dashboard-columns">
        <section className="panel">
          <div className="section-heading">
            <div>
              <h2>Coming up next</h2>
              <p>Your next reason to get out and play.</p>
            </div>
            <Link className="text-button" to="/bookings">
              View all
            </Link>
          </div>
          {upcoming.isPending ? (
            <Skeleton count={2} />
          ) : upcoming.error ? (
            <ErrorPanel error={upcoming.error} retry={upcoming.refetch} />
          ) : next.length ? (
            next.map((b) => (
              <article className="reservation-card" key={b.id}>
                <div className="date-tile">
                  <strong>{b.bookingDate.slice(8)}</strong>
                  <span>
                    {new Date(`${b.bookingDate}T12:00:00Z`).toLocaleString(
                      "en",
                      { month: "short", timeZone: "UTC" },
                    )}
                  </span>
                </div>
                <div>
                  <h3>{b.facilityName}</h3>
                  <p>
                    <Clock3 size={14} />
                    {time(b.startTime)} – {time(b.endTime)}
                    <span>· {b.participantCount} players</span>
                  </p>
                </div>
                <Status value={b.status} />
              </article>
            ))
          ) : (
            <Empty
              title="Your next game starts here"
              action={
                <Link className="button secondary" to="/book">
                  Find a time to play
                </Link>
              }
            >
              No upcoming reservations in the loaded schedule.
            </Empty>
          )}
        </section>
        <section className="panel availability-panel">
          <div className="section-heading">
            <div>
              <p className="eyebrow">TODAY ON CAMPUS</p>
              <h2>A window for your game</h2>
            </div>
            <Sparkles size={20} />
          </div>
          {facilities.error ? (
            <ErrorPanel error={facilities.error} retry={facilities.refetch} />
          ) : !first && !facilities.isPending ? (
            <Empty title="No active facilities" />
          ) : availability.isPending || facilities.isPending ? (
            <Skeleton count={1} />
          ) : availability.error ? (
            <ErrorPanel
              error={availability.error}
              retry={availability.refetch}
            />
          ) : (
            <>
              <h3>{first?.name}</h3>
              <p className="icon-line">
                <MapPin size={15} />
                {first?.location}
              </p>
              <div className="window-list">
                {availability.data?.content[0]?.freeWindows
                  .slice(0, 3)
                  .map((w) => (
                    <Link
                      key={w.startTime}
                      to={`/book?facilityId=${first?.id}&date=${today()}&startTime=${time(w.startTime)}`}
                    >
                      <CircleCheck size={16} />
                      {time(w.startTime)} – {time(w.endTime)}
                      <span>Free window</span>
                    </Link>
                  ))}
              </div>
              {!availability.data?.content[0]?.freeWindows.length && (
                <p>No free windows remain today.</p>
              )}
              <p className="small-copy">
                Availability is a preview. Your booking is confirmed after
                submission.
              </p>
              <Link
                className="text-button"
                to={`/calendar?facilityId=${first?.id}`}
              >
                Open availability calendar
              </Link>
            </>
          )}
        </section>
      </div>
      <section>
        <div className="section-heading section-spaced">
          <div>
            <p className="eyebrow">FIND YOUR SPACE</p>
            <h2>A sport for every kind of day</h2>
          </div>
          <Link className="text-button" to="/facilities">
            Explore all facilities
          </Link>
        </div>
        {facilities.isPending ? (
          <Skeleton />
        ) : facilities.error ? (
          <ErrorPanel error={facilities.error} retry={facilities.refetch} />
        ) : !facilities.data?.content.length ? (
          <Empty title="No facilities available" />
        ) : (
          <div className="facility-grid">
            {facilities.data.content.map((f) => (
              <FacilityCard key={f.id} facility={f} />
            ))}
          </div>
        )}
      </section>
      <section className="panel section-spaced">
        <div className="section-heading">
          <h2>Recent reservations</h2>
          <Link to="/bookings" className="text-button">
            Booking history
          </Link>
        </div>
        {recent.isPending ? (
          <Skeleton count={1} />
        ) : recent.error ? (
          <ErrorPanel error={recent.error} retry={recent.refetch} />
        ) : !recent.data?.content.length ? (
          <p className="muted">
            Your reservations will appear here after you book.
          </p>
        ) : (
          <div className="activity-list">
            {recent.data.content.map((b) => (
              <div key={b.id}>
                <span className="activity-icon">
                  <CalendarCheck2 size={18} />
                </span>
                <div>
                  <strong>{b.facilityName}</strong>
                  <p>
                    {formatDate(b.bookingDate, true)} · {time(b.startTime)} · #
                    {b.id}
                  </p>
                </div>
                <Status value={b.status} />
              </div>
            ))}
          </div>
        )}
      </section>
      {completed.error && (
        <ErrorPanel error={completed.error} retry={completed.refetch} />
      )}
      <p className="small-copy">
        Counts and reservations come from your account. Dates follow the campus
        time zone.
      </p>
    </>
  );
}
