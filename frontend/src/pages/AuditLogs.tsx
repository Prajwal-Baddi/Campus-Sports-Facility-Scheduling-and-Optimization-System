import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import { adminApi } from "../api/adminApi";
import type { Params } from "../types";
import { formatInstant, label } from "../utils/domain";
import {
  Empty,
  ErrorPanel,
  PageHeading,
  Pagination,
  Skeleton,
} from "../components/Common";
const actions = [
  "USER_REGISTERED",
  "FACULTY_ACCESS_CHANGED",
  "FACILITY_CREATED",
  "FACILITY_UPDATED",
  "MAINTENANCE_SCHEDULED",
  "BOOKING_CREATED",
  "BOOKING_CANCELLED",
  "BOOKING_RESCHEDULED",
  "BOOKING_DISPLACED",
  "BOOKING_REJECTED",
  "PRIORITY_OVERRIDE",
  "ALLOCATION_DECISION",
];
export default function AuditLogs() {
  const [page, setPage] = useState(0);
  const [filters, setFilters] = useState<Params>({});
  const query = useQuery({
    queryKey: ["audit", filters, page],
    queryFn: () => adminApi.audits({ ...filters, page, size: 15 }),
  });
  return (
    <>
      <PageHeading
        eyebrow="SYSTEM ADMINISTRATION"
        title="Every important change, accounted for."
        description="Review the backend audit trail for campus operations."
      />
      <form
        className="filter-bar"
        onSubmit={(e) => {
          e.preventDefault();
          const d = new FormData(e.currentTarget);
          setPage(0);
          setFilters({
            action: String(d.get("action")) || undefined,
            actorId: d.get("actor") ? Number(d.get("actor")) : undefined,
            entityId: d.get("entity") ? Number(d.get("entity")) : undefined,
          });
        }}
      >
        <label>
          Action
          <select name="action">
            <option value="">All actions</option>
            {actions.map((a) => (
              <option value={a} key={a}>
                {label(a)}
              </option>
            ))}
          </select>
        </label>
        <label>
          Actor ID
          <input type="number" name="actor" min="1" />
        </label>
        <label>
          Entity ID
          <input type="number" name="entity" min="1" />
        </label>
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
          <Empty title="No audit events match these filters" />
        ) : (
          <div className="table-scroll">
            <table>
              <thead>
                <tr>
                  <th>Time</th>
                  <th>Action</th>
                  <th>Actor</th>
                  <th>Entity</th>
                  <th>Details</th>
                </tr>
              </thead>
              <tbody>
                {query.data.content.map((a) => (
                  <tr key={a.id}>
                    <td>
                      {formatInstant(a.occurredAt)}
                      <small>Event #{a.id}</small>
                    </td>
                    <td>{label(a.action)}</td>
                    <td>
                      {a.actorName || "System"}
                      {a.actorId && <small>#{a.actorId}</small>}
                    </td>
                    <td>
                      {a.entityType}
                      <small>#{a.entityId}</small>
                    </td>
                    <td>
                      <details>
                        <summary>View details</summary>
                        <p>{a.reason || "No reason recorded."}</p>
                        {a.metadata && (
                          <pre className="metadata">{a.metadata}</pre>
                        )}
                      </details>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
      {query.data && <Pagination {...query.data} onChange={setPage} />}
    </>
  );
}
