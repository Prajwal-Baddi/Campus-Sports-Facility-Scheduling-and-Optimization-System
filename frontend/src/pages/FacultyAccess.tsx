import { useRef, useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { adminApi } from "../api/adminApi";
import { Empty, ErrorPanel, PageHeading, Pagination, Skeleton } from "../components/Common";
import { isAdmin, label } from "../utils/domain";

export default function FacultyAccess() {
  const [page, setPage] = useState(0);
  const [email, setEmail] = useState("");
  const [search, setSearch] = useState("");
  const decisionField = useRef<HTMLSelectElement>(null);
  const queryClient = useQueryClient();
  const query = useQuery({
    queryKey: ["faculty-access", page, search],
    queryFn: () => adminApi.facultyAccess(page, search),
  });
  const decision = useMutation({
    mutationFn: adminApi.decideFacultyAccess,
    onSuccess: async () => {
      setEmail("");
      setPage(0);
      await queryClient.invalidateQueries({ queryKey: ["faculty-access"] });
    },
  });

  return (
    <>
      <PageHeading
        title="Faculty access"
        description="Find any account by name or email. Verify staff affiliation against the official roster before approving faculty access."
      />
      <form
        className="filter-bar"
        onSubmit={(event) => {
          event.preventDefault();
          const form = event.currentTarget;
          const fields = new FormData(form);
          decision.mutate({
            email: email.trim(),
            approved: fields.get("decision") === "approve",
            reason: String(fields.get("reason")).trim(),
          }, { onSuccess: () => form.reset() });
        }}
      >
        <label>
          Account email
          <input type="email" name="email" maxLength={255} value={email} onChange={(event) => setEmail(event.target.value)} required />
        </label>
        <label>
          Decision
          <select ref={decisionField} name="decision" defaultValue="" required>
            <option value="" disabled>Choose a decision</option>
            <option value="approve">Approve faculty access</option>
            <option value="revoke">Revoke faculty access</option>
          </select>
        </label>
        <label>
          Review reason
          <input name="reason" maxLength={500} required />
        </label>
        <button className="button primary" disabled={decision.isPending} type="submit">
          {decision.isPending ? "Saving..." : "Save decision"}
        </button>
      </form>
      {decision.error && <ErrorPanel error={decision.error} />}
      {decision.data && (
        <p role="status">
          {decision.data.approved ? "Faculty access approved for " : "Faculty access removed for "}
          {decision.data.email}.
        </p>
      )}
      <form className="filter-bar" onSubmit={(event) => {
        event.preventDefault();
        const fields = new FormData(event.currentTarget);
        setSearch(String(fields.get("search") ?? "").trim());
        setPage(0);
      }}>
        <label>
          Search users
          <input name="search" maxLength={255} placeholder="Name or email" />
        </label>
        <button className="button secondary" type="submit">Search</button>
      </form>
      <section className="panel table-panel" aria-label="All user accounts">
        {query.isPending ? (
          <Skeleton />
        ) : query.error ? (
          <ErrorPanel error={query.error} retry={query.refetch} />
        ) : (
          <>
            {query.data.content.length === 0 ? (
              <Empty title="No users match this search" />
            ) : (
              <div className="table-scroll">
                <table>
                  <thead>
                    <tr><th>Name</th><th>Email</th><th>Role</th><th>Account status</th><th>Faculty access</th><th>Action</th></tr>
                  </thead>
                  <tbody>
                    {query.data.content.map((account) => (
                      <tr key={account.id}>
                        <td>{account.name}</td>
                        <td>{account.email}</td>
                        <td>{label(account.effectiveRole)}</td>
                        <td>{account.active ? "Active" : "Inactive"}</td>
                        <td>{account.approved ? "Approved" : account.assignedRole === "FACULTY_STAFF" ? "Pending review" : "None"}</td>
                        <td>
                          <button
                            className="button secondary small"
                            type="button"
                            disabled={decision.isPending || isAdmin(account.assignedRole) || (!account.active && account.assignedRole !== "FACULTY_STAFF")}
                            aria-label={"Review " + account.email}
                            onClick={() => {
                              decision.reset();
                              setEmail(account.email);
                              decisionField.current?.focus();
                            }}
                          >
                            Review
                          </button>
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
            <Pagination
              page={page}
              totalPages={query.data.totalPages}
              totalElements={query.data.totalElements}
              onChange={setPage}
            />
          </>
        )}
      </section>
    </>
  );
}
