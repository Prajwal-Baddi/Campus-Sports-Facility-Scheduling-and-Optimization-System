import { Link } from "react-router-dom";
import { CheckCircle2 } from "lucide-react";
import type { BookingResult } from "../types";
import { formatDate, time, label } from "../utils/domain";
import { Notice, PageHeading, Status } from "./Common";
export function BookingConfirmation({
  confirmed,
  onReset,
}: {
  confirmed: BookingResult;
  onReset: () => void;
}) {
  const b = confirmed.booking;
  const waiting = b.status === "WAITLISTED";
  return (
    <>
      <PageHeading
        eyebrow="YOUR NEXT GAME"
        title={
          b.status === "CONFIRMED"
            ? "You’re booked. See you on the court."
            : waiting ? "You have joined the waitlist." : "Your booking response is ready."
        }
      />
      <section className="confirmation panel">
        <span className="confirmation-icon">
          <CheckCircle2 size={38} />
        </span>
        <p className="eyebrow">
          BOOKING REFERENCE #{String(b.id).padStart(4, "0")}
        </p>
        <h2>{b.facilityName}</h2>
        <Status value={b.status} />
        <dl className="detail-list">
          <div>
            <dt>Date</dt>
            <dd>{formatDate(b.bookingDate)}</dd>
          </div>
          <div>
            <dt>Time</dt>
            <dd>
              {time(b.startTime)} – {time(b.endTime)}
            </dd>
          </div>
          <div>
            <dt>Participants</dt>
            <dd>{b.participantCount}</dd>
          </div>
          <div>
            <dt>Category</dt>
            <dd>{label(b.category)}</dd>
          </div>
        </dl>
        {waiting && <Notice>Your request is saved. The highest-priority eligible request is confirmed when a slot is released. Check My bookings for updates.</Notice>}
        {confirmed.displacedBookingIds.length > 0 && (
          <Notice>
            This override displaced {confirmed.displacedBookingIds.length}{" "}
            booking(s):{" "}
            {confirmed.displacedBookingIds.map((id) => `#${id}`).join(", ")}.
          </Notice>
        )}
        <div className="dialog-actions">
          <Link className="button primary" to="/bookings">
            View my bookings
          </Link>
          <button className="button secondary" onClick={onReset}>
            Book another session
          </button>
        </div>
      </section>
    </>
  );
}
