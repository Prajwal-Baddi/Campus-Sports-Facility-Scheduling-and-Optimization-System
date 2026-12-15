import { useState } from "react";
import { Link, useParams } from "react-router-dom";
import { MapPin, Users, Clock3, CalendarDays } from "lucide-react";
import { useFacility, useAvailability } from "../hooks/queries";
import { addDays, label, policy, time, today } from "../utils/domain";
import {
  Empty,
  ErrorPanel,
  Notice,
  PageHeading,
  Skeleton,
} from "../components/Common";
import { SportArt } from "../components/SportArt";
export default function FacilityDetail() {
  const id = Number(useParams().id);
  const [date, setDate] = useState(today());
  const facility = useFacility(id);
  const availability = useAvailability(id, date);
  if (!Number.isFinite(id) || id <= 0)
    return <Empty title="Invalid facility reference" />;
  if (facility.isPending) return <Skeleton />;
  if (facility.error)
    return <ErrorPanel error={facility.error} retry={facility.refetch} />;
  const f = facility.data!;
  return (
    <>
      <Link className="text-button back-link" to="/facilities">
        All facilities
      </Link>
      <PageHeading
        eyebrow={label(f.sportType)}
        title={f.name}
        description={f.location}
        action={
          f.active && (
            <Link
              to={`/book?facilityId=${id}&date=${date}`}
              className="button primary"
            >
              Book this facility
            </Link>
          )
        }
      />
      <SportArt sport={f.sportType} large />
      <div className="detail-columns">
        <section className="panel">
          <h2>A space for your game</h2>
          <div className="facility-facts">
            <div>
              <MapPin />
              <span>
                Location<strong>{f.location}</strong>
              </span>
            </div>
            <div>
              <Users />
              <span>
                Capacity<strong>{f.capacity} participants</strong>
              </span>
            </div>
            <div>
              <Clock3 />
              <span>
                Operating hours
                <strong>
                  {time(f.openingTime)} – {time(f.closingTime)}
                </strong>
              </span>
            </div>
          </div>
          <h3>Before you play</h3>
          <p>
            {f.restrictions ||
              "No additional restrictions are listed for this facility."}
          </p>
          <span
            className={`status ${f.active ? "status-confirmed" : "status-cancelled"}`}
          >
            {f.active ? "Operational" : "Inactive"}
          </span>
        </section>
        <section className="panel">
          <div className="section-heading">
            <h2>Find an open window</h2>
            <CalendarDays size={20} />
          </div>
          <label>
            Booking date
            <input
              type="date"
              required
              value={date}
              min={today()}
              max={addDays(today(), policy.advance)}
              onChange={(e) => {
                if (e.target.value) setDate(e.target.value);
              }}
            />
          </label>
          {availability.isPending ? (
            <Skeleton count={1} />
          ) : availability.error ? (
            <ErrorPanel
              error={availability.error}
              retry={availability.refetch}
            />
          ) : !availability.data?.content[0]?.freeWindows.length ? (
            <Empty title="No free windows">
              Choose another date or explore a different facility.
            </Empty>
          ) : (
            <div className="window-list">
              {availability.data.content[0].freeWindows.map((w) => (
                <Link
                  key={w.startTime}
                  to={`/book?facilityId=${id}&date=${date}&startTime=${time(w.startTime)}`}
                >
                  <span>
                    {time(w.startTime)} – {time(w.endTime)}
                  </span>
                  <span>Available</span>
                </Link>
              ))}
            </div>
          )}
          <Link
            className="text-button"
            to={`/calendar?facilityId=${id}&date=${date}`}
          >
            View available and unavailable time slots
          </Link>
          <Notice>
            Free windows are advisory. Booking confirms your reservation after a
            fresh availability check.
          </Notice>
        </section>
      </div>
    </>
  );
}
