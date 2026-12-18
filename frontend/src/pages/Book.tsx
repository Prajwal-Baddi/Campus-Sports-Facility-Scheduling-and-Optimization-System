import { BookingFields } from "../components/BookingFields";
import { BookingConfirmation } from "../components/BookingConfirmation";
import { useRef, useState } from "react";
import { Link, useSearchParams } from "react-router-dom";
import { useMutation } from "@tanstack/react-query";
import {
  CalendarCheck2,
  Check,
  CheckCircle2,
  Clock3,
  MapPin,
  ShieldAlert,
  Users,
} from "lucide-react";
import { bookingsApi } from "../api/bookingsApi";
import { schedulingApi } from "../api/schedulingApi";
import { ApiError } from "../api/client";
import { useAuth } from "../context/AuthContext";
import { useToast } from "../context/ToastContext";
import {
  useAvailability,
  useFacilities,
  useFacility,
  useRefreshScheduling,
} from "../hooks/queries";
import {
  addDays,
  categories,
  clock,
  formatDate,
  canRequestOverride,
  inputDate,
  label,
  minutes,
  policy,
  sports,
  time,
  today,
  validateBooking,
} from "../utils/domain";
import type {
  Alternative,
  AlternativesResult,
  BookingInput,
  BookingResult,
  Sport,
} from "../types";
import {
  Empty,
  ErrorPanel,
  LoadingButton,
  Modal,
  Notice,
  PageHeading,
  Skeleton,
  Status,
} from "../components/Common";
import { SportArt } from "../components/SportArt";
const steps = [
  "Choose a facility",
  "Pick a date",
  "Choose your time",
  "Session details",
  "Review & book",
];
export default function Book() {
  const [params] = useSearchParams();
  const { session } = useAuth();
  const user = session!.user;
  const allowedCategories = categories(user.role);
  const [step, setStep] = useState(0);
  const [sport, setSport] = useState("");
  const [draft, setInput] = useState<BookingInput>(() => ({
    facilityId: Number(params.get("facilityId")) || 0,
    date: inputDate(params.get("date")),
    startTime: params.get("startTime") || "",
    endTime: params.get("endTime") || "",
    participantCount: 1,
    category: allowedCategories[0],
    purpose: "",
    overrideRequested: params.get("override") === "true" && canRequestOverride(user.role, categories(user.role)[0]),
    overrideReason: "",
  }));
  const input = allowedCategories.includes(draft.category)
    ? draft
    : {
        ...draft,
        category: allowedCategories[0],
        overrideRequested: false,
        overrideReason: "",
      };
  const [validation, setValidation] = useState("");
  const [confirmed, setConfirmed] = useState<BookingResult | null>(null);
  const [overrideDialog, setOverrideDialog] = useState(false);
  const [preflight, setPreflight] = useState<{
    key: string;
    result: AlternativesResult;
  } | null>(null);
  const locked = useRef(false);
  const refresh = useRefreshScheduling();
  const toast = useToast();
  const facilities = useFacilities({
    size: 100,
    active: true,
    sportType: sport || undefined,
  });
  const facility = useFacility(input.facilityId);
  const f = facility.data;
  const availability = useAvailability(input.facilityId, input.date);
  const create = useMutation({
    mutationFn: bookingsApi.create,
    onSuccess: async (result) => {
      setConfirmed(result);
      setOverrideDialog(false);
      toast("Booking response received. Your reservation details are ready.");
      await refresh();
    },
    onSettled: () => {
      locked.current = false;
    },
  });
  const alternatives = useMutation({ mutationFn: schedulingApi.alternatives });
  const preview = useMutation({
    mutationFn: schedulingApi.alternatives,
    onSuccess: (result, requestedInput) =>
      setPreflight({ key: JSON.stringify(requestedInput), result }),
  });
  const update = (next: Partial<BookingInput>) => {
    setInput((old) => ({ ...old, ...next }));
    setPreflight(null);
    setValidation("");
    create.reset();
    alternatives.reset();
    preview.reset();
  };
  const currentPreview =
    preflight?.key === JSON.stringify(input)
      ? preflight.result.requestedDecision
      : null;
  const submit = () => {
    if (locked.current || create.isPending) return;
    const error = validateBooking(input);
    if (error) {
      setValidation(error);
      return;
    }
    locked.current = true;
    create.mutate(input);
  };
  const next = () => {
    let error = "";
    if (step === 0 && (!f || !f.active))
      error = "Select an operational facility.";
    if (
      step === 1 &&
      (!input.date ||
        input.date < today() ||
        input.date > addDays(today(), policy.advance))
    )
      error = `Choose a date from today through ${formatDate(addDays(today(), policy.advance))}.`;
    if (step === 2) {
      error = validateBooking({ ...input, overrideRequested: false }) || "";
      if (
        !error &&
        f &&
        (minutes(input.startTime) < minutes(f.openingTime) ||
          minutes(input.endTime) > minutes(f.closingTime))
      )
        error = "Choose times within this facility's operating hours.";
    }
    if (step === 3) {
      error = validateBooking(input) || "";
      if (f && input.participantCount > f.capacity)
        error = `This facility holds at most ${f.capacity} participants.`;
    }
    setValidation(error);
    if (!error) setStep((v) => v + 1);
  };
  const chooseAlternative = (a: Alternative) => {
    update({
      facilityId: a.facilityId,
      date: a.date,
      startTime: time(a.startTime),
      endTime: time(a.endTime),
      overrideRequested: false,
    });
    setSport("");
    setStep(4);
  };
  if (confirmed)
    return (
      <BookingConfirmation
        confirmed={confirmed}
        onReset={() => {
          setConfirmed(null);
          update({ startTime: "", endTime: "", overrideRequested: false });
          setStep(0);
        }}
      />
    );

  return (
    <>
      <PageHeading
        eyebrow="MAKE TIME FOR YOUR GAME"
        title="A few steps closer to the court."
        description="Choose your space, find your time, and let’s make it happen."
      />
      <ol className="booking-stepper">
        {steps.map((s, i) => (
          <li
            key={s}
            className={`${step === i ? "current" : ""} ${step > i ? "done" : ""}`}
          >
            <span>{step > i ? <Check size={15} /> : i + 1}</span>
            <strong>{s}</strong>
          </li>
        ))}
      </ol>
      <div className="booking-layout">
        <section className="panel booking-form">
          <p className="eyebrow">STEP {step + 1} OF 5</p>
          <h2>{steps[step]}</h2>
          <BookingFields
            step={step}
            input={input}
            update={update}
            sport={sport}
            setSport={setSport}
            facilities={facilities}
            facility={facility}
            availability={availability}
          />
          {step === 4 && (
            <>
              <p>Check the details before sending your booking request.</p>
              <dl className="detail-list">
                <div>
                  <dt>Facility</dt>
                  <dd>{f?.name || `#${input.facilityId}`}</dd>
                </div>
                <div>
                  <dt>Date</dt>
                  <dd>{formatDate(input.date)}</dd>
                </div>
                <div>
                  <dt>Time</dt>
                  <dd>
                    {time(input.startTime)} – {time(input.endTime)}
                  </dd>
                </div>
                <div>
                  <dt>Participants</dt>
                  <dd>{input.participantCount}</dd>
                </div>
                <div>
                  <dt>Category</dt>
                  <dd>{label(input.category)}</dd>
                </div>
                {input.purpose && (
                  <div>
                    <dt>Purpose</dt>
                    <dd>{input.purpose}</dd>
                  </div>
                )}
              </dl>
              {input.overrideRequested &&
                canRequestOverride(user.role, input.category) && (
                  <div className="override-box">
                    <h3>
                      <ShieldAlert size={19} />
                      Priority override
                    </h3>
                    <p>{input.overrideReason}</p>
                    <button
                      className="button secondary"
                      disabled={preview.isPending}
                      onClick={() => preview.mutate(input)}
                    >
                      {preview.isPending
                        ? "Checking eligibility…"
                        : "Check override eligibility"}
                    </button>
                    {preview.error && <ErrorPanel error={preview.error} />}{" "}
                    {currentPreview && (
                      <>
                        <p>
                          <strong>{label(currentPreview.outcome)}</strong> ·{" "}
                          {currentPreview.displacedBookingIds.length}{" "}
                          potentially impacted booking(s)
                        </p>
                        {currentPreview.displacedBookingIds.length > 0 && (
                          <p>
                            Booking references:{" "}
                            {currentPreview.displacedBookingIds
                              .map((id) => `#${id}`)
                              .join(", ")}
                          </p>
                        )}
                        {currentPreview.rejectionReasons.map((r) => (
                          <p className="field-error" key={r.code}>
                            {r.message}
                          </p>
                        ))}
                      </>
                    )}
                  </div>
                )}
              <Notice>
                Submitting asks the backend to reserve this slot. Availability
                can change while you review.
              </Notice>
            </>
          )}
          {validation && (
            <p role="alert" className="field-error">
              {validation}
            </p>
          )}
          {create.error && (
            <>
              <ErrorPanel error={create.error} />
              {create.error instanceof ApiError &&
                (create.error.status === 0 || create.error.status >= 500) && (
                  <Notice>
                    If the response was interrupted, check My bookings before
                    submitting again to avoid a duplicate reservation.
                  </Notice>
                )}
            </>
          )}
          <div className="booking-form-actions">
            {step > 0 && (
              <button
                className="button secondary"
                disabled={create.isPending}
                onClick={() => {
                  create.reset();
                  setValidation("");
                  setStep((v) => v - 1);
                }}
              >
                Back
              </button>
            )}
            {step < 4 ? (
              <button className="button primary" onClick={next}>
                Continue
              </button>
            ) : (
              <button
                className="button primary"
                disabled={
                  create.isPending ||
                  (input.overrideRequested &&
                    (!currentPreview || currentPreview.outcome === "REJECT"))
                }
                onClick={() =>
                  input.overrideRequested ? setOverrideDialog(true) : submit()
                }
              >
                {create.isPending
                  ? "Submitting request…"
                  : input.overrideRequested
                    ? "Review override impact"
                    : "Confirm booking"}
              </button>
            )}
          </div>
          {step === 4 && (
            <div className="alternatives-section">
              <div className="section-heading">
                <h3>Need another option?</h3>
                <button
                  className="text-button"
                  disabled={alternatives.isPending || create.isPending}
                  onClick={() =>
                    alternatives.mutate({
                      ...input,
                      overrideRequested: false,
                      overrideReason: undefined,
                    })
                  }
                >
                  {alternatives.isPending
                    ? "Finding options…"
                    : "Find alternative slots"}
                </button>
              </div>
              {alternatives.error && <ErrorPanel error={alternatives.error} />}{" "}
              {alternatives.data && (
                <>
                  <p className="small-copy">
                    Suggestions are advisory and still require a booking
                    request.
                  </p>
                  {alternatives.data.alternatives.length ? (
                    alternatives.data.alternatives.map((a) => (
                      <article
                        className="alternative-card"
                        key={`${a.facilityId}-${a.startTime}`}
                      >
                        <span className="alternative-rank">{a.rank}</span>
                        <div>
                          <h3>{a.facilityName}</h3>
                          <p>
                            {formatDate(a.date, true)} · {time(a.startTime)} –{" "}
                            {time(a.endTime)}
                          </p>
                          <small>
                            {a.location} · Capacity {a.capacity}
                            {a.sameFacility ? " · Same facility" : ""}
                          </small>
                          {a.restrictions && (
                            <p className="small-copy">{a.restrictions}</p>
                          )}
                        </div>
                        <button
                          className="button secondary small"
                          onClick={() => chooseAlternative(a)}
                        >
                          Select alternative
                        </button>
                      </article>
                    ))
                  ) : (
                    <Empty title="No alternatives found">
                      Try a different date or facility.
                    </Empty>
                  )}
                </>
              )}
            </div>
          )}
        </section>
        <aside className="booking-aside">
          <div className="panel">
            <span className="aside-icon">
              <CalendarCheck2 size={25} />
            </span>
            <h3>A good game starts with a plan.</h3>
            <p>
              Choose a space that fits your group and give yourself time to get
              there.
            </p>
            <ul className="booking-tips">
              <li>
                <Check size={17} />
                Review facility restrictions
              </li>
              <li>
                <Users size={17} />
                Stay within participant capacity
              </li>
              <li>
                <Clock3 size={17} />
                Arrive ready for your time slot
              </li>
            </ul>
            {f?.restrictions && (
              <div className="facility-rule">
                <strong>At {f.name}</strong>
                <p>{f.restrictions}</p>
              </div>
            )}
          </div>
        </aside>
      </div>
      {overrideDialog && (
        <Modal
          title="Confirm priority override"
          busy={create.isPending}
          onClose={() => setOverrideDialog(false)}
        >
          <Notice>
            This action may displace existing reservations. The backend rechecks
            eligibility and the exact impacted bookings under its facility lock.
          </Notice>
          <p>
            {f?.name} · {formatDate(input.date)} · {time(input.startTime)} –{" "}
            {time(input.endTime)}
          </p>
          <p>
            <strong>
              {currentPreview?.displacedBookingIds.length || 0} potentially
              impacted booking(s)
            </strong>{" "}
            in the latest advisory check.
          </p>
          <p>Justification: {input.overrideReason}</p>
          {create.error && <ErrorPanel error={create.error} />}
          <div className="dialog-actions">
            <button
              className="button secondary"
              disabled={create.isPending}
              onClick={() => setOverrideDialog(false)}
            >
              Go back
            </button>
            <button
              className="button danger"
              disabled={create.isPending}
              onClick={submit}
            >
              {create.isPending ? "Submitting…" : "Confirm override request"}
            </button>
          </div>
        </Modal>
      )}
    </>
  );
}
