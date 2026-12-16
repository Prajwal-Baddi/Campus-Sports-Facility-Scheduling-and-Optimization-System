import { useState } from "react";
import { useQuery } from "@tanstack/react-query";
import {
  Bar,
  BarChart,
  CartesianGrid,
  ResponsiveContainer,
  Tooltip,
  XAxis,
  YAxis,
} from "recharts";
import { adminApi } from "../api/adminApi";
import { addDays, formatDate, label, today } from "../utils/domain";
import {
  Empty,
  ErrorPanel,
  Notice,
  PageHeading,
  Skeleton,
  Status,
} from "../components/Common";
export default function Reports() {
  const [range, setRange] = useState({
    fromDate: addDays(today(), -30),
    toDate: today(),
  });
  const [validation, setValidation] = useState("");
  const query = useQuery({
    queryKey: ["report", range],
    queryFn: () => adminApi.report(range),
  });
  const r = query.data;
  return (
    <>
      <PageHeading
        eyebrow="SYSTEM ADMINISTRATION"
        title="A clearer view of campus sport."
        description="Booking counts and transaction metrics from the reporting API."
      />
      <form
        className="filter-bar"
        onSubmit={(e) => {
          e.preventDefault();
          const d = new FormData(e.currentTarget);
          const next = {
            fromDate: String(d.get("from")),
            toDate: String(d.get("to")),
          };
          if (
            next.fromDate > next.toDate ||
            next.toDate > addDays(next.fromDate, 366)
          ) {
            setValidation("Choose an ordered date range of at most 366 days.");
            return;
          }
          setValidation("");
          setRange(next);
        }}
      >
        <label>
          From date
          <input
            name="from"
            type="date"
            required
            defaultValue={range.fromDate}
          />
        </label>
        <label>
          To date
          <input name="to" type="date" required defaultValue={range.toDate} />
        </label>
        <button type="submit" className="button primary">
          Update report
        </button>
      </form>
      {validation && (
        <p className="field-error" role="alert">
          {validation}
        </p>
      )}
      {query.isPending ? (
        <Skeleton count={3} />
      ) : query.error ? (
        <ErrorPanel error={query.error} retry={query.refetch} />
      ) : (
        r && (
          <>
            <div className="stats-grid">
              {[
                {
                  name: "Total bookings",
                  value: r.bookingsByStatus.reduce(
                    (sum, s) => sum + s.bookingCount,
                    0,
                  ),
                },
                {
                  name: "Confirmed",
                  value:
                    r.bookingsByStatus.find((s) => s.status === "CONFIRMED")
                      ?.bookingCount || 0,
                },
                {
                  name: "Cancelled",
                  value:
                    r.bookingsByStatus.find((s) => s.status === "CANCELLED")
                      ?.bookingCount || 0,
                },
              ].map((s) => (
                <div className="stat-card" key={s.name}>
                  <span>{s.name}</span>
                  <strong>{s.value}</strong>
                  <small>
                    {formatDate(r.fromDate, true)} –{" "}
                    {formatDate(r.toDate, true)}
                  </small>
                </div>
              ))}
            </div>
            <div className="detail-columns">
              <section className="panel">
                <h2>Confirmed bookings by facility</h2>
                {r.confirmedBookingsByFacility.length ? (
                  <>
                    <div
                      className="report-chart"
                      role="img"
                      aria-label="Bar chart of confirmed booking counts by facility. The same data is listed in the table below."
                    >
                      <ResponsiveContainer width="100%" height="100%">
                        <BarChart
                          data={r.confirmedBookingsByFacility}
                          layout="vertical"
                          margin={{ left: 8, right: 20 }}
                        >
                          <CartesianGrid
                            strokeDasharray="3 3"
                            horizontal={false}
                            stroke="var(--chart-grid)"
                          />
                          <XAxis
                            type="number"
                            allowDecimals={false}
                            stroke="var(--muted)"
                            tick={{ fill: "var(--muted)" }}
                          />
                          <YAxis
                            type="category"
                            dataKey="facilityName"
                            width={120}
                            stroke="var(--muted)"
                            tick={{ fontSize: 12, fill: "var(--muted)" }}
                          />
                          <Tooltip
                            contentStyle={{
                              background: "var(--surface)",
                              border: "1px solid var(--line)",
                              borderRadius: 8,
                              color: "var(--text)",
                            }}
                            labelStyle={{ color: "var(--text)" }}
                            itemStyle={{ color: "var(--text)" }}
                            cursor={{ fill: "var(--surface-hover)" }}
                          />
                          <Bar
                            dataKey="bookingCount"
                            name="Confirmed bookings"
                            fill="var(--chart-bar)"
                            radius={[0, 5, 5, 0]}
                          />
                        </BarChart>
                      </ResponsiveContainer>
                    </div>
                    <div className="table-scroll">
                      <table>
                        <thead>
                          <tr>
                            <th>Facility</th>
                            <th>Confirmed bookings</th>
                          </tr>
                        </thead>
                        <tbody>
                          {r.confirmedBookingsByFacility.map((f) => (
                            <tr key={f.facilityId}>
                              <td>{f.facilityName}</td>
                              <td>{f.bookingCount}</td>
                            </tr>
                          ))}
                        </tbody>
                      </table>
                    </div>
                  </>
                ) : (
                  <Empty title="No confirmed bookings in this range" />
                )}
              </section>
              <section className="panel">
                <h2>Booking status</h2>
                {r.bookingsByStatus.length ? (
                  <div className="report-list">
                    {r.bookingsByStatus.map((s) => (
                      <div key={s.status}>
                        <Status value={s.status} />
                        <strong>{s.bookingCount}</strong>
                      </div>
                    ))}
                  </div>
                ) : (
                  <p>No bookings in the selected range.</p>
                )}
                <h2 className="section-spaced">Confirmed booking categories</h2>
                {r.confirmedBookingsByCategory.length ? (
                  <div className="report-list">
                    {r.confirmedBookingsByCategory.map((c) => (
                      <div key={c.category}>
                        <span>{label(c.category)}</span>
                        <strong>{c.bookingCount}</strong>
                      </div>
                    ))}
                  </div>
                ) : (
                  <p>No category counts in this range.</p>
                )}
              </section>
            </div>
            <section className="panel section-spaced">
              <h2>Transaction performance</h2>
              <p className="small-copy">{r.metricsScope}</p>
              {r.operations.length ? (
                <div className="table-scroll">
                  <table>
                    <thead>
                      <tr>
                        <th>Operation</th>
                        <th>Executions</th>
                        <th>Committed</th>
                        <th>Failed</th>
                        <th>Retried attempts</th>
                        <th>Exhausted</th>
                        <th>Mean ms</th>
                        <th>Max ms</th>
                      </tr>
                    </thead>
                    <tbody>
                      {r.operations.map((o) => (
                        <tr key={o.operation}>
                          <td>{o.operation}</td>
                          <td>{o.executions}</td>
                          <td>{o.succeeded}</td>
                          <td>{o.failed}</td>
                          <td>{o.retriedAttempts}</td>
                          <td>{o.exhausted}</td>
                          <td>{o.meanMillis}</td>
                          <td>{o.maxMillis}</td>
                        </tr>
                      ))}
                    </tbody>
                  </table>
                </div>
              ) : (
                <p>
                  No operation metrics have been recorded on this server
                  instance.
                </p>
              )}
            </section>
            <Notice>
              The reporting API provides booking counts, not occupied-hour
              utilization, sport-wise usage, or booking trends. No utilization
              percentage or trend is inferred from these counts.
            </Notice>
          </>
        )
      )}
    </>
  );
}
