import { useState } from "react";
import { useMutation } from "@tanstack/react-query";
import { Plus, Pencil, Building2 } from "lucide-react";
import { useFacilities, useRefreshScheduling } from "../hooks/queries";
import { adminApi } from "../api/adminApi";
import { useToast } from "../context/ToastContext";
import { label, sports, time } from "../utils/domain";
import type { Facility, FacilityInput } from "../types";
import {
  Empty,
  ErrorPanel,
  LoadingButton,
  Modal,
  Notice,
  PageHeading,
  Pagination,
  Skeleton,
} from "../components/Common";
export default function AdminFacilities() {
  const [page, setPage] = useState(0);
  const [search, setSearch] = useState("");
  const [editing, setEditing] = useState<Facility | "new" | null>(null);
  const [validation, setValidation] = useState("");
  const [status, setStatus] = useState(true);
  const refresh = useRefreshScheduling();
  const toast = useToast();
  const query = useFacilities({ page, size: 10, name: search || undefined });
  const current = editing && editing !== "new" ? editing : null;
  const mutation = useMutation({
    mutationFn: (body: FacilityInput & { active?: boolean }) =>
      current
        ? adminApi.updateFacility(current.id, body)
        : adminApi.createFacility(body),
    onSuccess: async () => {
      await refresh();
      toast(current ? "Facility updated." : "Facility created.");
      setEditing(null);
    },
  });
  const open = (f: Facility | "new") => {
    mutation.reset();
    setValidation("");
    setStatus(f === "new" ? true : f.active);
    setEditing(f);
  };
  return (
    <>
      <PageHeading
        eyebrow="CAMPUS OPERATIONS"
        title="Great spaces, well managed."
        description="Keep facilities, operating hours, and campus guidelines up to date."
        action={
          <button className="button primary" onClick={() => open("new")}>
            <Plus size={18} />
            Add facility
          </button>
        }
      />
      <form
        className="filter-bar"
        onSubmit={(e) => {
          e.preventDefault();
          setPage(0);
          setSearch(String(new FormData(e.currentTarget).get("name")).trim());
        }}
      >
        <label className="grow">
          Search facilities
          <input
            name="name"
            placeholder="Search by facility name"
            maxLength={100}
          />
        </label>
        <button className="button secondary" type="submit">
          Search
        </button>
      </form>
      <section className="panel table-panel">
        {query.isPending ? (
          <Skeleton />
        ) : query.error ? (
          <ErrorPanel error={query.error} retry={query.refetch} />
        ) : !query.data?.content.length ? (
          <Empty title="No facilities to show" />
        ) : (
          <div className="table-scroll">
            <table>
              <thead>
                <tr>
                  <th>Facility</th>
                  <th>Capacity</th>
                  <th>Hours</th>
                  <th>Status</th>
                  <th>Action</th>
                </tr>
              </thead>
              <tbody>
                {query.data.content.map((f) => (
                  <tr key={f.id}>
                    <td>
                      <strong>{f.name}</strong>
                      <small>
                        {label(f.sportType)} · {f.location}
                      </small>
                    </td>
                    <td>{f.capacity}</td>
                    <td>
                      {time(f.openingTime)} – {time(f.closingTime)}
                    </td>
                    <td>
                      <span
                        className={`status ${f.active ? "status-confirmed" : "status-cancelled"}`}
                      >
                        {f.active ? "Operational" : "Inactive"}
                      </span>
                    </td>
                    <td>
                      <button
                        className="button secondary small"
                        aria-label={`Edit ${f.name}`}
                        onClick={() => open(f)}
                      >
                        <Pencil size={14} />
                        Edit
                      </button>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
      </section>
      {query.data && <Pagination {...query.data} onChange={setPage} />}
      {editing && (
        <Modal
          title={current ? "Edit facility" : "Add a campus facility"}
          onClose={() => setEditing(null)}
          busy={mutation.isPending}
        >
          <form
            className="form-stack"
            onSubmit={(e) => {
              e.preventDefault();
              const d = new FormData(e.currentTarget);
              const body: FacilityInput & { active?: boolean } = {
                name: String(d.get("name")).trim(),
                sportType: d.get("sport") as FacilityInput["sportType"],
                location: String(d.get("location")).trim(),
                capacity: Number(d.get("capacity")),
                openingTime: String(d.get("opening")),
                closingTime: String(d.get("closing")),
                restrictions: String(d.get("restrictions")).trim(),
                ...(current ? { active: status } : {}),
              };
              if (body.openingTime >= body.closingTime) {
                setValidation("Closing time must be after opening time.");
                return;
              }
              setValidation("");
              mutation.mutate(body);
            }}
          >
            <label>
              Facility name
              <input
                name="name"
                required
                maxLength={100}
                defaultValue={current?.name}
              />
            </label>
            <div className="form-grid">
              <label>
                Sport
                <select
                  name="sport"
                  defaultValue={current?.sportType || "BADMINTON"}
                >
                  {sports.map((s) => (
                    <option key={s} value={s}>
                      {label(s)}
                    </option>
                  ))}
                </select>
              </label>
              <label>
                Capacity
                <input
                  name="capacity"
                  type="number"
                  min="1"
                  max="10000"
                  required
                  defaultValue={current?.capacity}
                />
              </label>
            </div>
            <label>
              Location
              <input
                name="location"
                required
                maxLength={255}
                defaultValue={current?.location}
              />
            </label>
            <div className="form-grid">
              <label>
                Opening time
                <input
                  name="opening"
                  type="time"
                  required
                  defaultValue={current ? time(current.openingTime) : "06:00"}
                />
              </label>
              <label>
                Closing time
                <input
                  name="closing"
                  type="time"
                  required
                  defaultValue={current ? time(current.closingTime) : "22:00"}
                />
              </label>
            </div>
            <label>
              Restrictions
              <textarea
                name="restrictions"
                maxLength={1000}
                rows={3}
                defaultValue={current?.restrictions}
              />
            </label>
            {current && (
              <label className="checkbox-label">
                <input
                  type="checkbox"
                  checked={status}
                  onChange={(e) => setStatus(e.target.checked)}
                />
                Operational and visible to ordinary users
              </label>
            )}
            {current && current.active !== status && (
              <Notice>
                Saving will {status ? "activate" : "deactivate"} this facility.
                Existing reservations are not automatically cancelled.
              </Notice>
            )}
            {validation && (
              <p className="field-error" role="alert">
                {validation}
              </p>
            )}
            {mutation.error && <ErrorPanel error={mutation.error} />}
            <div className="dialog-actions">
              <button
                type="button"
                className="button secondary"
                disabled={mutation.isPending}
                onClick={() => setEditing(null)}
              >
                Cancel
              </button>
              <LoadingButton pending={mutation.isPending}>
                <Building2 size={17} />
                {current ? "Save facility changes" : "Create facility"}
              </LoadingButton>
            </div>
          </form>
        </Modal>
      )}
    </>
  );
}
