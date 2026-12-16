import { useState } from "react";
import { Link } from "react-router-dom";
import { CalendarPlus } from "lucide-react";
import { useBookings } from "../hooks/queries";
import { label, statuses } from "../utils/domain";
import {
  Empty,
  ErrorPanel,
  PageHeading,
  Pagination,
  Skeleton,
} from "../components/Common";
import { BookingTable } from "../components/BookingTable";
import type { Params } from "../types";
export default function Bookings({ admin = false }: { admin?: boolean }) {
  const [page, setPage] = useState(0);
  const [filters, setFilters] = useState<Params>({});
  const query = useBookings({ ...filters, page, size: 10 }, admin);
  return (
    <>
      <PageHeading
        eyebrow={admin ? "CAMPUS OPERATIONS" : "YOUR TIME TO PLAY"}
        title={
          admin
            ? "Every reservation, in one place."
            : "Your games. All in one place."
        }
        description={
          admin
            ? "Review campus bookings and manage reservations with your authorized role."
            : "Keep track of your reservations, make a change, or plan your next session."
        }
        action={
          <Link className="button primary" to="/book">
            <CalendarPlus size={18} />
            {admin ? "Book or request override" : "New booking"}
          </Link>
        }
      />
      <form
        className="filter-bar"
        onSubmit={(e) => {
          e.preventDefault();
          const d = new FormData(e.currentTarget);
          setFilters({
            status: String(d.get("status")) || undefined,
            fromDate: String(d.get("from")) || undefined,
            toDate: String(d.get("to")) || undefined,
            ...(admin
              ? {
                  facilityId: d.get("facility")
                    ? Number(d.get("facility"))
                    : undefined,
                  userId: d.get("user") ? Number(d.get("user")) : undefined,
                }
              : {}),
          });
          setPage(0);
        }}
      >
        <label>
          Status
          <select name="status">
            <option value="">All statuses</option>
            {statuses.map((s) => (
              <option key={s} value={s}>
                {label(s)}
              </option>
            ))}
          </select>
        </label>
        <label>
          From date
          <input type="date" name="from" />
        </label>
        <label>
          To date
          <input type="date" name="to" />
        </label>
        {admin && (
          <>
            <label>
              Facility ID
              <input type="number" name="facility" min="1" />
            </label>
            <label>
              User ID
              <input type="number" name="user" min="1" />
            </label>
          </>
        )}
        <button className="button secondary" type="submit">
          Apply filters
        </button>
      </form>
      <section className="panel table-panel">
        {query.isPending ? (
          <Skeleton />
        ) : query.error ? (
          <ErrorPanel error={query.error} retry={query.refetch} />
        ) : !query.data?.content.length ? (
          <Empty
            title="No bookings to show"
            action={
              !admin && (
                <Link className="button primary" to="/book">
                  Book your first session
                </Link>
              )
            }
          >
            Try different filters, or make room for your next game.
          </Empty>
        ) : (
          <BookingTable bookings={query.data.content} admin={admin} />
        )}
      </section>
      {query.data && <Pagination {...query.data} onChange={setPage} />}
    </>
  );
}
