import { useMutation, useQueryClient } from "@tanstack/react-query";
import { Link, useLocation, useNavigate } from "react-router-dom";
import { authApi } from "../api/authApi";
import { ErrorPanel, LoadingButton } from "../components/Common";

export default function VerifyEmail() {
  const { hash, pathname } = useLocation();
  const navigate = useNavigate();
  const cache = useQueryClient();
  const token = new URLSearchParams(hash.slice(1)).get("token");
  const verification = useMutation({
    mutationFn: authApi.confirmVerification,
    onSuccess: () => {
      void cache.invalidateQueries({ queryKey: ["email-priority"] });
      void navigate(pathname, { replace: true });
    },
  });

  return (
    <main className="auth-form-side">
      <div className="auth-form form-stack">
        <h1>Verify your KLE Tech email</h1>
        {verification.isSuccess ? (
          <p role="status">Your email is verified and your booking priority is active.</p>
        ) : token && /^[0-9a-f]{64}$/i.test(token) ? (
          <form onSubmit={(event) => {
            event.preventDefault();
            verification.mutate(token);
          }}>
            <LoadingButton pending={verification.isPending}>Verify email</LoadingButton>
          </form>
        ) : (
          <p>This link is invalid. Request a new verification email from your profile.</p>
        )}
        {verification.isError && <ErrorPanel error={verification.error} />}
        <Link to="/profile">Go to profile</Link>
      </div>
    </main>
  );
}
