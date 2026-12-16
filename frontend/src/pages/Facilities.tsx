import { useState } from "react";
import { Link } from "react-router-dom";
import { CalendarDays, Search, SlidersHorizontal } from "lucide-react";
import { useFacilities } from "../hooks/queries";
import { sports, label } from "../utils/domain";
import {
  Empty,
  ErrorPanel,
  PageHeading,
  Pagination,
  Skeleton,
} from "../components/Common";
import { FacilityCard } from "../components/FacilityCard";
export default function Facilities() {
  const [page, setPage] = useState(0);
  const [filters, setFilters] = useState({
    sportType: "",
    name: "",
    minCapacity: "",
  });
  const query = useFacilities({
    page,
    size: 9,
    sportType: filters.sportType || undefined,
    name: filters.name || undefined,
    minCapacity: filters.minCapacity ? Number(filters.minCapacity) : undefined,
  });
  return (
    <>
      <PageHeading
        eyebrow="YOUR CAMPUS PLAYBOOK"
        title="Find your space to play."
        description="From a quick rally to a full team session, there’s a space for your game."
        action={
          <Link className="button secondary" to="/calendar">
            <CalendarDays size={18} />
            Availability calendar
          </Link>
        }
      />
      <form
        className="filter-bar"
        onSubmit={(e) => {
          e.preventDefault();
          const data = new FormData(e.currentTarget);
          setPage(0);
          setFilters({
            name: String(data.get("name")).trim(),
            sportType: String(data.get("sport")),
            minCapacity: String(data.get("capacity")),
          });
        }}
      >
        <label className="search-field">
          <Search size={18} />
          <input
            name="name"
            placeholder="Search facilities"
            aria-label="Search facilities"
            maxLength={100}
          />
        </label>
        <label className="sr-only" htmlFor="sport-filter">
          Sport
        </label>
        <select id="sport-filter" name="sport">
          <option value="">All sports</option>
          {sports.map((s) => (
            <option key={s} value={s}>
              {label(s)}
            </option>
          ))}
        </select>
        <input
          name="capacity"
          type="number"
          min="1"
          placeholder="Min. capacity"
          aria-label="Minimum capacity"
          className="capacity-filter"
        />
        <button className="button secondary" type="submit">
          <SlidersHorizontal size={16} />
          Apply filters
        </button>
      </form>
      <div className="section-heading result-heading">
        <p>
          {query.data
            ? `${query.data.totalElements} facilities to explore`
            : "Finding your next favourite space"}
        </p>
        <span className="small-copy">
          Choose a facility to see live availability
        </span>
      </div>
      {query.isPending ? (
        <Skeleton count={6} />
      ) : query.error ? (
        <ErrorPanel error={query.error} retry={query.refetch} />
      ) : !query.data?.content.length ? (
        <Empty title="No facilities match your search">
          Try another sport or a smaller group size.
        </Empty>
      ) : (
        <div className="facility-grid">
          {query.data.content.map((f) => (
            <FacilityCard key={f.id} facility={f} />
          ))}
        </div>
      )}
      {query.data && <Pagination {...query.data} onChange={setPage} />}
    </>
  );
}
