import type { Booking } from "../types";
import { formatDate, time, label } from "../utils/domain";
import { BookingActions } from "./BookingActions";
import { Status } from "./Common";
export function BookingTable({
  bookings,
  admin = false,
}: {
  bookings: Booking[];
  admin?: boolean;
}) {
  return (
    <div className="table-scroll">
      <table>
        <thead>
          <tr>
            <th>Reservation</th>
            {admin && <th>User</th>}
            <th>Date & time</th>
            <th>Participants</th>
            <th>Status</th>
            <th>
              <span className="sr-only">Actions</span>
            </th>
          </tr>
        </thead>
        <tbody>
          {bookings.map((b) => (
            <tr key={b.id}>
              <td>
                <strong>{b.facilityName}</strong>
                <small>
                  #{String(b.id).padStart(4, "0")} · {label(b.category)}
                </small>
              </td>
              {admin && <td>#{b.userId}</td>}
              <td>
                {formatDate(b.bookingDate, true)}
                <small>
                  {time(b.startTime)} – {time(b.endTime)}
                </small>
              </td>
              <td>{b.participantCount}</td>
              <td>
                <Status value={b.status} />
              </td>
              <td>
                <BookingActions booking={b} />
              </td>
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}
