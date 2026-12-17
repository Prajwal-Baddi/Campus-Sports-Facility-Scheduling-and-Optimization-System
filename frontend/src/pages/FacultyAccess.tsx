import { useState } from "react";
import { useMutation, useQuery, useQueryClient } from "@tanstack/react-query";
import { adminApi } from "../api/adminApi";
import { Empty, ErrorPanel, PageHeading, Pagination, Skeleton } from "../components/Common";

export default function FacultyAccess() {
  const [page, setPage] = useState(0);
  const [email, setEmail] = useState("");
  const queryClient = useQueryClient();
  const query = useQuery({
    queryKey: ["faculty-access", page],
    queryFn: () => adminApi.facultyAccess(page),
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
        description="Verify the account email against the official staff roster before approving access."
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
          <select name="decision" defaultValue="" required>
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
          {decision.data.approved ? "Faculty access approved for " : "Student access assigned to "}
          {decision.data.email}.
        </p>
      )}
      <section className="panel table-panel" aria-label="Faculty accounts">
        {query.isPending ? (
          <Skeleton />
        ) : query.error ? (
          <ErrorPanel error={query.error} retry={query.refetch} />
        ) : (
          <>
            {query.data.content.length === 0 ? (
              <Empty title="No faculty accounts on this page" />
            ) : (
              <div className="table-scroll">
                <table>
                  <thead>
                    <tr><th>Name</th><th>Email</th><th>Status</th><th>Action</th></tr>
                  </thead>
                  <tbody>
                    {query.data.content.map((account) => (
                      <tr key={account.id}>
                        <td>{account.name}</td>
                        <td>{account.email}</td>
                        <td>{account.approved ? "Approved" : "Pending review"}</td>
                        <td>
                          <button
                            className="button secondary small"
                            type="button"
                            disabled={decision.isPending}
                            aria-label={"Review " + account.email}
                            onClick={() => {
                              decision.reset();
                              setEmail(account.email);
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
