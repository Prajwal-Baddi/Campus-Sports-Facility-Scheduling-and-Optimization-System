import { useEffect, useRef } from "react";
import type { ReactNode } from "react";
import {
  AlertCircle,
  CalendarDays,
  ChevronLeft,
  ChevronRight,
  Loader2,
  RefreshCw,
  X,
} from "lucide-react";
import { ApiError } from "../api/client";
import { label } from "../utils/domain";
export function ErrorPanel({
  error,
  retry,
}: {
  error: unknown;
  retry?: () => unknown;
}) {
  const e =
    error instanceof Error
      ? error
      : new Error("Unable to complete this request.");
  return (
    <div className="error-panel" role="alert">
      <AlertCircle size={20} />
      <div>
        <strong>
          {e instanceof ApiError && e.status === 409
            ? "This slot or record has changed"
            : "We couldn’t complete that"}
        </strong>
        <p>{e.message}</p>
        {e instanceof ApiError && e.violations.length > 0 && (
          <ul>
            {e.violations.map((v, i) => (
              <li key={i}>
                {label(v.field)}: {v.message}
              </li>
            ))}
          </ul>
        )}
        {retry && (
          <button
            className="button secondary small"
            onClick={() => void retry()}
          >
            <RefreshCw size={14} />
            Try again
          </button>
        )}
      </div>
    </div>
  );
}
export function Skeleton({ count = 3 }: { count?: number }) {
  return (
    <div className="skeleton-grid" role="status" aria-label="Loading content">
      {Array.from({ length: count }, (_, i) => (
        <div className="skeleton" key={i}>
          <div />
          <div />
          <div />
        </div>
      ))}
    </div>
  );
}
export function Empty({
  title = "Nothing here yet",
  children,
  action,
}: {
  title?: string;
  children?: ReactNode;
  action?: ReactNode;
}) {
  return (
    <div className="empty">
      <span className="empty-icon">
        <CalendarDays size={26} />
      </span>
      <h3>{title}</h3>
      <p>{children}</p>
      {action}
    </div>
  );
}
export function Status({ value }: { value: string }) {
  return (
    <span className={`status status-${value.toLowerCase()}`}>
      {label(value)}
    </span>
  );
}
export function LoadingButton({
  pending,
  children,
}: {
  pending: boolean;
  children: ReactNode;
}) {
  return (
    <button type="submit" className="button primary" disabled={pending}>
      {pending && <Loader2 size={17} className="spin" />}
      {pending ? "Processing…" : children}
    </button>
  );
}
export function PageHeading({
  eyebrow,
  title,
  description,
  action,
}: {
  eyebrow?: string;
  title: string;
  description?: string;
  action?: ReactNode;
}) {
  return (
    <div className="page-heading">
      <div>
        {eyebrow && <p className="eyebrow">{eyebrow}</p>}
        <h1>{title}</h1>
        {description && <p>{description}</p>}
      </div>
      {action}
    </div>
  );
}
export function Pagination({
  page,
  totalPages,
  totalElements,
  onChange,
}: {
  page: number;
  totalPages: number;
  totalElements: number;
  onChange: (page: number) => void;
}) {
  return (
    <div className="pagination">
      <span>
        {totalElements} result{totalElements !== 1 ? "s" : ""} · Page{" "}
        {totalPages ? page + 1 : 0} of {totalPages}
      </span>
      <div>
        <button
          className="button secondary small"
          aria-label="Previous page"
          disabled={page <= 0}
          onClick={() => onChange(page - 1)}
        >
          <ChevronLeft size={16} />
          Previous
        </button>
        <button
          className="button secondary small"
          aria-label="Next page"
          disabled={page + 1 >= totalPages}
          onClick={() => onChange(page + 1)}
        >
          Next
          <ChevronRight size={16} />
        </button>
      </div>
    </div>
  );
}
export function Modal({
  title,
  children,
  onClose,
  busy = false,
}: {
  title: string;
  children: ReactNode;
  onClose: () => void;
  busy?: boolean;
}) {
  const ref = useRef<HTMLDialogElement>(null);
  useEffect(() => {
    const dialog = ref.current!;
    dialog.showModal();
    return () => dialog.close();
  }, []);
  return (
    <dialog
      ref={ref}
      className="modal"
      aria-label={title}
      onCancel={(e) => {
        e.preventDefault();
        if (!busy) onClose();
      }}
      onClick={(e) => {
        if (e.target === e.currentTarget && !busy) onClose();
      }}
    >
      <div className="modal-inner">
        <div className="section-heading">
          <h2>{title}</h2>
          <button
            type="button"
            className="icon-button"
            disabled={busy}
            aria-label="Close dialog"
            onClick={onClose}
          >
            <X size={20} />
          </button>
        </div>
        {children}
      </div>
    </dialog>
  );
}
export function Notice({ children }: { children: ReactNode }) {
  return (
    <div className="notice">
      <AlertCircle size={18} />
      <p>{children}</p>
    </div>
  );
}
