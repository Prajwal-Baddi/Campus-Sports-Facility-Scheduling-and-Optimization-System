import { useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { useQueries } from "@tanstack/react-query";
import { ChevronLeft, ChevronRight, CalendarDays } from "lucide-react";
import { useFacilities } from "../hooks/queries";
import { useAuth } from "../context/AuthContext";
import { facilitiesApi } from "../api/facilitiesApi";
import {
  addDays,
  clock,
  canRequestOverride,
  canReviewBookedSlot,
  formatDate,
  freeAt,
  inputDate,
  minutes,
  policy,
  today,
} from "../utils/domain";
import {
  ErrorPanel,
  Notice,
  PageHeading,
  Skeleton,
} from "../components/Common";
export default function Calendar() {
  const [params] = useSearchParams();
  const { session } = useAuth();
  const canReview = canRequestOverride(session?.user.role, "FACULTY_STAFF");
  const [selected, setSelected] = useState(
    Number(params.get("facilityId")) || 0,
  );
  const [date, setDate] = useState(inputDate(params.get("date")));
  const [weekly, setWeekly] = useState(true);
  const facilities = useFacilities({ size: 100, active: true });
  const id = selected || facilities.data?.content[0]?.id || 0;
  const f = facilities.data?.content.find((x) => x.id === id);
  const days = Array.from({ length: weekly ? 7 : 1 }, (_, i) =>
    addDays(date, i),
  );
  const queries = useQueries({
    queries: days.map((day) => ({
      queryKey: ["availability", id, day],
      queryFn: () => facilitiesApi.availability(id, day),
      enabled:
        id > 0 && day >= today() && day <= addDays(today(), policy.advance),
    })),
  });
  const range = f || queries.find((q) => q.data)?.data?.content[0];
  const start =
      Math.floor(minutes(range?.openingTime || "06:00") / policy.slot) *
      policy.slot,
    end = minutes(range?.closingTime || "22:00");
  const rows = Array.from(
    { length: Math.max(0, Math.ceil((end - start) / policy.slot)) },
    (_, i) => start + i * policy.slot,
  );
  return (
    <>
      <PageHeading
        eyebrow="MAKE YOUR NEXT MOVE"
        title="Your week, with room to play."
        description="Choose an available slot to start a booking. All times are campus local."
      />
      <div className="filter-bar">
        <label>
          Facility
          <select
            value={id}
            onChange={(e) => setSelected(Number(e.target.value))}
          >
            {facilities.data?.content.map((f) => (
              <option key={f.id} value={f.id}>
                {f.name}
              </option>
            ))}
            {!id && <option value="0">Choose a facility</option>}
          </select>
        </label>
        <label>
          Starting date
          <input
            type="date"
            value={date}
            min={today()}
            max={addDays(today(), policy.advance)}
            onChange={(e) => {
              if (e.target.value) setDate(e.target.value);
            }}
          />
        </label>
        <div className="segmented">
          <button
            className={!weekly ? "selected" : ""}
            onClick={() => setWeekly(false)}
          >
            Day
          </button>
          <button
            className={weekly ? "selected" : ""}
            onClick={() => setWeekly(true)}
          >
            Week
          </button>
        </div>
        <div className="calendar-navigation">
          <button
            className="icon-button"
            aria-label="Previous period"
            disabled={addDays(date, weekly ? -7 : -1) < today()}
            onClick={() => setDate(addDays(date, weekly ? -7 : -1))}
          >
            <ChevronLeft size={20} />
          </button>
          <button
            className="button secondary small"
            onClick={() => setDate(today())}
          >
            Today
          </button>
          <button
            className="icon-button"
            aria-label="Next period"
            disabled={
              addDays(date, weekly ? 7 : 1) > addDays(today(), policy.advance)
            }
            onClick={() => setDate(addDays(date, weekly ? 7 : 1))}
          >
            <ChevronRight size={20} />
          </button>
        </div>
      </div>
      {facilities.error && (
        <ErrorPanel error={facilities.error} retry={facilities.refetch} />
      )}
      <div className="calendar-legend">
        <span className="legend-free">Available</span>
        <span className="legend-blocked">Unavailable</span>
        {canReview && <span className="legend-override">Booked ? Review override</span>}
        <span>Availability can change before confirmation.</span>
      </div>
      {facilities.isPending ? (
        <Skeleton />
      ) : !id ? (
        <Notice>No active facilities are available.</Notice>
      ) : (
        <div className="panel calendar-panel">
          <div className="section-heading">
            <h2>
              <CalendarDays size={20} />
              {f?.name || "Facility availability"}
            </h2>
            <span className="small-copy">{policy.slot}-minute intervals</span>
          </div>
          <div className="table-scroll">
            <table className="calendar-table">
              <thead>
                <tr>
                  <th>Time</th>
                  {days.map((day) => (
                    <th
                      className={day === today() ? "calendar-today" : ""}
                      key={day}
                    >
                      {new Date(`${day}T12:00:00Z`).toLocaleDateString(
                        "en-IN",
                        { weekday: "short", timeZone: "UTC" },
                      )}
                      <strong>{formatDate(day, true)}</strong>
                    </th>
                  ))}
                </tr>
              </thead>
              <tbody>
                {rows.map((slot) => (
                  <tr key={slot}>
                    <th>{clock(slot)}</th>
                    {days.map((day, i) => {
                      const q = queries[i],
                        a = q.data?.content[0];
                      const outside =
                        day < today() || day > addDays(today(), policy.advance);
                      const available =
                        !!a?.bookable &&
                        freeAt(a.freeWindows, slot, slot + policy.min);
                      const showOverride = canReview && canReviewBookedSlot(a, slot);
                      const slotPath = "/book?facilityId=" + id + "&date=" + day + "&startTime=" + clock(slot);
                      return (
                        <td key={day}>
                          {outside ? (
                            <span className="slot outside">
                              Outside booking window
                            </span>
                          ) : q.isPending ? (
                            <span className="slot slot-loading">Loading</span>
                          ) : q.error ? (
                            <span className="slot slot-error">
                              Unavailable data
                            </span>
                          ) : available ? (
                            <Link
                              className="slot free"
                              aria-label={`Book ${day} at ${clock(slot)}`}
                              to={`/book?facilityId=${id}&date=${day}&startTime=${clock(slot)}&endTime=${clock(slot + policy.min)}`}
                            >
                              Available
                            </Link>
                          ) : showOverride ? (
                            <Link
                              className="slot booked-override"
                              aria-label={"Review override for " + day + " at " + clock(slot)}
                              to={slotPath + "&endTime=" + clock(slot + policy.min) + "&override=true"}
                            >
                              Review override
                            </Link>
                          ) : (
                            <span className="slot blocked">Unavailable</span>
                          )}
                        </td>
                      );
                    })}
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
          {queries.map(
            (q, i) =>
              q.error && (
                <ErrorPanel key={days[i]} error={q.error} retry={q.refetch} />
              ),
          )}
        </div>
      )}
      <Notice>
        The backend confirms the slot when you book. {canReview &&
          "Review override opens a booked time for an eligibility check and explicit confirmation."}
      </Notice>
      {facilities.data && facilities.data.totalPages > 1 && (
        <p className="small-copy">
          The selector shows the first 100 facilities. Open a facility’s detail
          page to book other search results.
        </p>
      )}
    </>
  );
}
