import { useState } from "react";
import { useMutation } from "@tanstack/react-query";
import { CalendarClock, XCircle } from "lucide-react";
import { bookingsApi } from "../api/bookingsApi";
import { useRefreshScheduling } from "../hooks/queries";
import { useToast } from "../context/ToastContext";
import type { Booking, RescheduleInput } from "../types";
import {
  addDays,
  campusNow,
  formatDate,
  label,
  policy,
  time,
  today,
  validateBooking,
} from "../utils/domain";
import { ErrorPanel, LoadingButton, Modal, Status } from "./Common";
export function BookingActions({ booking: b }: { booking: Booking }) {
  const [mode, setMode] = useState<"cancel" | "reschedule" | "detail" | null>(
    null,
  );
  const [validation, setValidation] = useState("");
  const refresh = useRefreshScheduling();
  const toast = useToast();
  const mutation = useMutation({
    mutationFn: async (data: {
      mode: "cancel" | "reschedule";
      body: RescheduleInput | string;
    }) =>
      data.mode === "cancel"
        ? bookingsApi.cancel(b.id, data.body as string)
        : bookingsApi.reschedule(b.id, data.body as RescheduleInput),
    onSuccess: async () => {
      await refresh();
      toast(mode === "cancel" ? "Booking cancelled." : "Booking rescheduled.");
      setMode(null);
    },
  });
  const open = (next: typeof mode) => {
    mutation.reset();
    setValidation("");
    setMode(next);
  };
  const editable =
    b.status === "CONFIRMED" &&
    `${b.bookingDate}T${time(b.endTime)}:00` >= campusNow();
  return (
    <>
      <div className="row-actions">
        <button className="text-button" onClick={() => open("detail")}>
          Details
        </button>
        {(editable || b.status === "WAITLISTED") && (
          <>
            {editable && <button
              className="icon-button"
              aria-label={`Reschedule booking ${b.id}`}
              onClick={() => open("reschedule")}
            >
              <CalendarClock size={17} />
            </button>}
            <button
              className="icon-button danger-text"
              aria-label={`Cancel booking ${b.id}`}
              onClick={() => open("cancel")}
            >
              <XCircle size={17} />
            </button>
          </>
        )}
      </div>
      {mode && (
        <Modal
          title={
            mode === "cancel"
              ? `Cancel booking #${b.id}?`
              : mode === "reschedule"
                ? `Reschedule booking #${b.id}`
                : `Booking #${b.id}`
          }
          onClose={() => setMode(null)}
          busy={mutation.isPending}
        >
          <div className="booking-summary">
            <strong>{b.facilityName}</strong>
            <span>
              {formatDate(b.bookingDate)} · {time(b.startTime)} –{" "}
              {time(b.endTime)}
            </span>
            <Status value={b.status} />
          </div>
          {mode === "detail" ? (
            <dl className="detail-list">
              <div>
                <dt>Participants</dt>
                <dd>{b.participantCount}</dd>
              </div>
              <div>
                <dt>Category</dt>
                <dd>{label(b.category)}</dd>
              </div>
              <div>
                <dt>Purpose</dt>
                <dd>{b.purpose || "Not provided"}</dd>
              </div>
              <div>
                <dt>Policy</dt>
                <dd>{b.policyReference}</dd>
              </div>
              {b.statusReason && (
                <div>
                  <dt>Status reason</dt>
                  <dd>{b.statusReason}</dd>
                </div>
              )}
            </dl>
          ) : (
            <form
              className="form-stack"
              onSubmit={(e) => {
                e.preventDefault();
                const data = new FormData(e.currentTarget);
                if (mode === "cancel") {
                  mutation.mutate({
                    mode,
                    body: String(data.get("reason") || ""),
                  });
                  return;
                }
                const body = {
                  newDate: String(data.get("date")),
                  newStartTime: String(data.get("start")),
                  newEndTime: String(data.get("end")),
                  reason: String(data.get("reason") || ""),
                };
                const error = validateBooking({
                  facilityId: b.facilityId,
                  date: body.newDate,
                  startTime: body.newStartTime,
                  endTime: body.newEndTime,
                  participantCount: b.participantCount,
                  category: b.category,
                });
                if (error) {
                  setValidation(error);
                  return;
                }
                setValidation("");
                mutation.mutate({ mode: "reschedule", body });
              }}
            >
              {mode === "cancel" ? (
                <p>
                  This releases your reservation. The cancellation is saved in
                  your booking history.
                </p>
              ) : (
                <>
                  <p>
                    Choose a new time at the same facility. Your current booking
                    stays in place if the new slot is rejected.
                  </p>
                  <label>
                    New date
                    <input
                      type="date"
                      name="date"
                      required
                      min={today()}
                      max={addDays(today(), policy.advance)}
                      defaultValue={b.bookingDate}
                    />
                  </label>
                  <div className="form-grid">
                    <label>
                      New start time
                      <input
                        name="start"
                        type="time"
                        step={policy.slot * 60}
                        required
                        defaultValue={time(b.startTime)}
                      />
                    </label>
                    <label>
                      New end time
                      <input
                        name="end"
                        type="time"
                        step={policy.slot * 60}
                        required
                        defaultValue={time(b.endTime)}
                      />
                    </label>
                  </div>
                </>
              )}
              <label>
                Reason <span className="optional">Optional</span>
                <textarea name="reason" maxLength={500} rows={3} />
              </label>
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
                  onClick={() => setMode(null)}
                >
                  Keep booking
                </button>
                <LoadingButton pending={mutation.isPending}>
                  {mode === "cancel"
                    ? "Confirm cancellation"
                    : "Confirm reschedule"}
                </LoadingButton>
              </div>
            </form>
          )}
        </Modal>
      )}
    </>
  );
}
