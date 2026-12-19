import { useAuth } from "../context/AuthContext";
import type { BookingInput } from "../types";
import type {
  useFacilities,
  useFacility,
  useAvailability,
} from "../hooks/queries";
import {
  addDays,
  categories,
  clock,
  formatDate,
  canRequestOverride,
  canReviewBookedSlot,
  label,
  minutes,
  policy,
  sports,
  time,
  today,
} from "../utils/domain";
import { Clock3, MapPin } from "lucide-react";
import { ErrorPanel, Notice, Skeleton } from "./Common";
import { SportArt } from "./SportArt";
import type { Sport } from "../types";
interface Props {
  step: number;
  input: BookingInput;
  update: (next: Partial<BookingInput>) => void;
  sport: string;
  setSport: (value: string) => void;
  facilities: ReturnType<typeof useFacilities>;
  facility: ReturnType<typeof useFacility>;
  availability: ReturnType<typeof useAvailability>;
}
export function BookingFields({
  step,
  input,
  update,
  sport,
  setSport,
  facilities,
  facility,
  availability,
}: Props) {
  const { session } = useAuth();
  const user = session!.user;
  const f = facility.data;
  const day = step === 2 ? availability.data?.content[0] : undefined;
  const candidateStarts = (day?.overrideWindows ?? []).flatMap((window) => {
    const start = Math.ceil(minutes(window.startTime) / policy.slot) * policy.slot;
    const last = minutes(window.endTime) - policy.min;
    return Array.from({ length: Math.max(0, Math.floor((last - start) / policy.slot) + 1) },
      (_, index) => start + index * policy.slot).filter((slot) => canReviewBookedSlot(day, slot));
  });
  return (
    <>
      {step === 0 && (
        <>
          <p>Find the right space for your sport.</p>
          <label>
            Sport
            <select
              value={sport}
              onChange={(e) => {
                setSport(e.target.value);
                update({ facilityId: 0, startTime: "", endTime: "" });
              }}
            >
              <option value="">All sports</option>
              {sports.map((s) => (
                <option key={s} value={s}>
                  {label(s)}
                </option>
              ))}
            </select>
          </label>
          <label>
            Facility
            <select
              value={input.facilityId}
              onChange={(e) =>
                update({
                  facilityId: Number(e.target.value),
                  startTime: "",
                  endTime: "",
                })
              }
            >
              <option value="0">Select a facility</option>
              {facilities.data?.content.map((f) => (
                <option key={f.id} value={f.id}>
                  {f.name} · up to {f.capacity}
                </option>
              ))}
              {f && !facilities.data?.content.some((x) => x.id === f.id) && (
                <option value={f.id}>{f.name}</option>
              )}
            </select>
          </label>
          {facilities.isPending && <Skeleton count={1} />}{" "}
          {facilities.error && (
            <ErrorPanel error={facilities.error} retry={facilities.refetch} />
          )}{" "}
          {facility.error && (
            <ErrorPanel error={facility.error} retry={facility.refetch} />
          )}{" "}
          {facilities.data && facilities.data.totalPages > 1 && (
            <p className="small-copy">
              First 100 matches shown. Use Explore facilities to search further
              and select Book now.
            </p>
          )}
          {f && (
            <div className="selected-facility">
              <SportArt sport={f.sportType as Sport} />
              <div>
                <h3>{f.name}</h3>
                <p className="icon-line">
                  <MapPin size={15} />
                  {f.location}
                </p>
                <p>
                  {time(f.openingTime)} – {time(f.closingTime)} · {f.capacity}{" "}
                  participants
                </p>
              </div>
            </div>
          )}
        </>
      )}
      {step === 1 && (
        <>
          <p>Pick a day to get your team together.</p>
          <label>
            Booking date
            <input
              type="date"
              value={input.date}
              min={today()}
              max={addDays(today(), policy.advance)}
              required
              onChange={(e) =>
                update({ date: e.target.value, startTime: "", endTime: "" })
              }
            />
          </label>
          <Notice>
            Bookings are accepted up to {policy.advance} days ahead, subject to
            campus policy.
          </Notice>
        </>
      )}
      {step === 2 && (
        <>
          <p>Choose an interval inside the facility’s operating hours.</p>
          <div className="form-grid">
            <label>
              Start time
              <input
                aria-label="Start time"
                type="time"
                step={policy.slot * 60}
                min={f?.openingTime.slice(0, 5)}
                max={f?.closingTime.slice(0, 5)}
                value={input.startTime}
                onChange={(e) => update({ startTime: e.target.value })}
              />
            </label>
            <label>
              End time
              <input
                aria-label="End time"
                type="time"
                step={policy.slot * 60}
                min={f?.openingTime.slice(0, 5)}
                max={f?.closingTime.slice(0, 5)}
                value={input.endTime}
                onChange={(e) => update({ endTime: e.target.value })}
              />
            </label>
          </div>
          <p className="small-copy">
            Use {policy.slot}-minute boundaries. Duration: {policy.min}–
            {policy.max} minutes.
          </p>
          <h3>Free windows on {formatDate(input.date, true)}</h3>
          {availability.isPending ? (
            <Skeleton count={1} />
          ) : availability.error ? (
            <ErrorPanel
              error={availability.error}
              retry={availability.refetch}
            />
          ) : availability.data?.content[0]?.freeWindows.length ? (
            <div className="time-options">
              {availability.data.content[0].freeWindows.map((w) => (
                <button
                  type="button"
                  className="time-option"
                  key={w.startTime}
                  onClick={() =>
                    update({
                      overrideRequested: false,
                      startTime: time(w.startTime),
                      endTime: clock(
                        Math.min(
                          minutes(w.endTime),
                          minutes(w.startTime) + Math.max(policy.min, 60),
                        ),
                      ),
                    })
                  }
                >
                  <Clock3 size={15} />
                  {time(w.startTime)} – {time(w.endTime)}
                </button>
              ))}
            </div>
          ) : (
            <Notice>
              No free windows are listed for this date. Enter your preferred time
              above to join the waitlist if it is already booked.
            </Notice>
          )}
          {!availability.error && canRequestOverride(user.role, "FACULTY_STAFF") && candidateStarts.length > 0 && (
            <>
              <h3>Booked times for override review</h3>
              <div className="time-options">
                {candidateStarts.map((slot) => (
                  <button type="button" className="time-option" key={slot} onClick={() => update({
                    startTime: clock(slot),
                    endTime: clock(slot + policy.min),
                    category: user.role === "FACULTY_STAFF" ? "FACULTY_STAFF" : input.category,
                    overrideRequested: true,
                  })}>
                    {clock(slot)} to {clock(slot + policy.min)} ? Review override
                  </button>
                ))}
              </div>
            </>
          )}
          <Notice>
            If your requested time is already booked, your request joins the
            waitlist. The highest-priority eligible request is confirmed when
            the slot is released; equal priorities use request order.
          </Notice>
        </>
      )}
      {step === 3 && (
        <>
          <p>A few details to get your session ready.</p>
          <label>
            Number of participants
            <input
              type="number"
              min="1"
              max={f?.capacity || 10000}
              value={input.participantCount || ""}
              onChange={(e) =>
                update({ participantCount: Number(e.target.value) })
              }
            />
          </label>
          <label>
            Booking category
            <select
              value={input.category}
              onChange={(e) =>
                update({
                  category: e.target.value as BookingInput["category"],
                  overrideRequested: false,
                })
              }
            >
              {categories(user.role).map((c) => (
                <option key={c} value={c}>
                  {label(c)}
                </option>
              ))}
            </select>
          </label>
          <label>
            Purpose <span className="optional">Optional</span>
            <textarea
              value={input.purpose}
              rows={3}
              maxLength={255}
              placeholder="e.g. Team practice or a friendly match"
              onChange={(e) => update({ purpose: e.target.value })}
            />
          </label>
          {canRequestOverride(user.role, input.category) && (
            <div className="override-box">
              <label className="checkbox-label">
                <input
                  type="checkbox"
                  checked={input.overrideRequested}
                  onChange={(e) =>
                    update({ overrideRequested: e.target.checked })
                  }
                />
                {user.role === "FACULTY_STAFF"
                  ? "Request faculty priority override"
                  : "Request institutional priority override"}
              </label>
              <p>
                {user.role === "FACULTY_STAFF"
                  ? "Faculty/Staff bookings may replace student reservations only. A justification and sufficient notice are required. Purpose alone does not request an override."
                  : "For authorized administrators. May displace eligible existing bookings when campus policy permits it."}
              </p>
              {input.overrideRequested && (
                <label>
                  Required justification
                  <textarea
                    required
                    minLength={20}
                    maxLength={500}
                    rows={3}
                    value={input.overrideReason}
                    onChange={(e) => update({ overrideReason: e.target.value })}
                  />
                </label>
              )}
            </div>
          )}
        </>
      )}
    </>
  );
}
