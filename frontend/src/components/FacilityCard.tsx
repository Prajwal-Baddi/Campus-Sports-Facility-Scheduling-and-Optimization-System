import { Link } from "react-router-dom";
import { Clock3, MapPin, Users } from "lucide-react";
import type { Facility } from "../types";
import { label, time } from "../utils/domain";
import { SportArt } from "./SportArt";
export function FacilityCard({ facility: f }: { facility: Facility }) {
  return (
    <article className="facility-card">
      <Link to={`/facilities/${f.id}`} aria-label={`View ${f.name}`}>
        <SportArt sport={f.sportType} />
      </Link>
      <div className="facility-card-body">
        <div className="section-heading">
          <span className="eyebrow">{label(f.sportType)}</span>
          <span
            className={`status ${f.active ? "status-confirmed" : "status-cancelled"}`}
          >
            {f.active ? "Operational" : "Inactive"}
          </span>
        </div>
        <h3>
          <Link to={`/facilities/${f.id}`}>{f.name}</Link>
        </h3>
        <p className="icon-line">
          <MapPin size={15} />
          {f.location}
        </p>
        <div className="facility-meta">
          <span>
            <Users size={15} />
            Up to {f.capacity}
          </span>
          <span>
            <Clock3 size={15} />
            {time(f.openingTime)} – {time(f.closingTime)}
          </span>
        </div>
        {f.restrictions && <p className="restriction">{f.restrictions}</p>}
        <div className="card-actions">
          <Link className="button secondary" to={`/facilities/${f.id}`}>
            View availability
          </Link>
          <Link
            className={`button primary ${!f.active ? "disabled-link" : ""}`}
            aria-disabled={!f.active}
            to={`/book?facilityId=${f.id}`}
          >
            Book now
          </Link>
        </div>
      </div>
    </article>
  );
}
