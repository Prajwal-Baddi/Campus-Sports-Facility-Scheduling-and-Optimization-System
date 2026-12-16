import { useState } from "react";
import { Link } from "react-router-dom";
import { useMutation } from "@tanstack/react-query";
import { Wrench, CheckCircle2 } from "lucide-react";
import { useFacilities, useRefreshScheduling } from "../hooks/queries";
import { adminApi } from "../api/adminApi";
import { useToast } from "../context/ToastContext";
import type { MaintenanceInput } from "../types";
import { ErrorPanel, Modal, Notice, PageHeading } from "../components/Common";
export default function Maintenance() {
  const facilities = useFacilities({ size: 100 });
  const [draft, setDraft] = useState<{
    id: number;
    body: MaintenanceInput;
  } | null>(null);
  const [error, setError] = useState("");
  const refresh = useRefreshScheduling();
  const toast = useToast();
  const mutation = useMutation({
    mutationFn: (v: { id: number; body: MaintenanceInput }) =>
      adminApi.maintenance(v.id, v.body),
    onSuccess: async () => {
      setDraft(null);
      await refresh();
      toast("Maintenance window scheduled.");
    },
  });
  return (
    <>
      <PageHeading
        eyebrow="CAMPUS OPERATIONS"
        title="Keep every space game ready."
        description="Schedule maintenance windows and review reservations that need follow-up."
      />
      <div className="detail-columns">
        <section className="panel">
          <h2>
            <Wrench size={20} />
            Schedule maintenance
          </h2>
          {facilities.error && (
            <ErrorPanel error={facilities.error} retry={facilities.refetch} />
          )}
          <form
            className="form-stack"
            onSubmit={(e) => {
              e.preventDefault();
              const d = new FormData(e.currentTarget);
              const body = {
                startDateTime: String(d.get("start")),
                endDateTime: String(d.get("end")),
                reason: String(d.get("reason")).trim(),
              };
              if (body.startDateTime >= body.endDateTime || !body.reason) {
                setError("Provide a reason and an end after the start.");
                return;
              }
              setError("");
              mutation.reset();
              setDraft({ id: Number(d.get("facility")), body });
            }}
          >
            <label>
              Facility
              <select name="facility" required defaultValue="">
                <option value="" disabled>
                  Choose a facility
                </option>
                {facilities.data?.content.map((f) => (
                  <option key={f.id} value={f.id}>
                    {f.name}
                  </option>
                ))}
              </select>
            </label>
            <label>
              Start date and time
              <input name="start" type="datetime-local" required />
            </label>
            <label>
              End date and time
              <input name="end" type="datetime-local" required />
            </label>
            <label>
              Reason
              <textarea
                name="reason"
                required
                maxLength={500}
                rows={4}
                placeholder="Describe the work being carried out"
              />
            </label>
            {error && (
              <p className="field-error" role="alert">
                {error}
              </p>
            )}
            <button
              type="submit"
              className="button primary"
              disabled={facilities.isPending || mutation.isPending}
            >
              Review maintenance window
            </button>
          </form>
        </section>
        <section className="panel">
          <h2>What happens next</h2>
          <p>
            New bookings cannot overlap a scheduled maintenance window. Existing
            overlapping bookings are reported by the backend and remain
            confirmed until an authorized person takes action.
          </p>
          <Notice>
            The API supports creating maintenance windows, but does not expose
            maintenance history or deletion. The most recently created window is
            shown below for this page session.
          </Notice>
          {mutation.data && (
            <div className="maintenance-result">
              <CheckCircle2 className="success-text" />
              <h3>Maintenance #{mutation.data.id} scheduled</h3>
              <p>
                {mutation.data.startDateTime.replace("T", " ")} to{" "}
                {mutation.data.endDateTime.replace("T", " ")}
              </p>
              <p>{mutation.data.reason}</p>
              <h3>Reservations requiring follow-up</h3>
              {mutation.data.overlappingConfirmedBookingIds.length ? (
                <p>
                  {mutation.data.overlappingConfirmedBookingIds
                    .map((id) => `#${id}`)
                    .join(", ")}
                </p>
              ) : (
                <p>No overlapping confirmed bookings were reported.</p>
              )}
              {!mutation.data.overlapListComplete && (
                <Notice>
                  The overlap list is incomplete. Search all bookings for this
                  facility and date range.
                </Notice>
              )}
              <Link className="button secondary" to="/admin/bookings">
                Review campus bookings
              </Link>
            </div>
          )}
        </section>
      </div>
      {draft && (
        <Modal
          title="Confirm maintenance window"
          busy={mutation.isPending}
          onClose={() => setDraft(null)}
        >
          <p>
            <strong>
              {facilities.data?.content.find((f) => f.id === draft.id)?.name}
            </strong>
          </p>
          <p>
            {draft.body.startDateTime.replace("T", " ")} –{" "}
            {draft.body.endDateTime.replace("T", " ")}
          </p>
          <p>{draft.body.reason}</p>
          <Notice>
            This makes the interval unavailable for new bookings. Review any
            existing overlapping reservations after scheduling.
          </Notice>
          {mutation.error && <ErrorPanel error={mutation.error} />}
          <div className="dialog-actions">
            <button
              className="button secondary"
              disabled={mutation.isPending}
              onClick={() => setDraft(null)}
            >
              Go back
            </button>
            <button
              className="button primary"
              disabled={mutation.isPending}
              onClick={() => mutation.mutate(draft)}
            >
              {mutation.isPending ? "Scheduling…" : "Confirm maintenance"}
            </button>
          </div>
        </Modal>
      )}
    </>
  );
}
