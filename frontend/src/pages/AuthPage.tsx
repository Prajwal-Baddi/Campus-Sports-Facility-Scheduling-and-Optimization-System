import { ThemeToggle } from "../components/ThemeToggle";
import { useState } from "react";
import { Link, useLocation, useNavigate } from "react-router-dom";
import { useMutation } from "@tanstack/react-query";
import { Eye, EyeOff, Check, ShieldCheck } from "lucide-react";
import { authApi } from "../api/authApi";
import { useAuth } from "../context/AuthContext";
import { useToast } from "../context/ToastContext";
import { Brand } from "../components/Layout";
import { ErrorPanel, LoadingButton } from "../components/Common";
import { SportArt } from "../components/SportArt";
import type { Role } from "../types";
export default function AuthPage({ register = false }: { register?: boolean }) {
  const { signIn } = useAuth();
  const navigate = useNavigate();
  const location = useLocation();
  const toast = useToast();
  const [visible, setVisible] = useState(false);
  const [validation, setValidation] = useState("");
  const mutation = useMutation({
    mutationFn: async (form: HTMLFormElement) => {
      const data = new FormData(form);
      const email = String(data.get("email")).trim(),
        password = String(data.get("password"));
      if (register) {
        await authApi.register({
          name: String(data.get("name")).trim(),
          email,
          password,
          role: data.get("role") as Role,
        });
        return null;
      }
      return authApi.login(email, password);
    },
    onSuccess: (result) => {
      if (!result) {
        toast("Account created. Sign in to start booking.");
        navigate("/login", { replace: true });
      } else {
        signIn(result);
        const target = (location.state as { from?: string } | null)?.from;
        navigate(
          target?.startsWith("/") && !target.startsWith("//") ? target : "/",
          { replace: true },
        );
      }
    },
  });
  return (
    <div className="auth-layout">
      <div className="auth-theme-toggle">
        <ThemeToggle />
      </div>
      <section className="auth-story">
        <Brand />
        <div className="auth-story-copy">
          <span className="eyebrow">
            A LITTLE LESS PLANNING. A LOT MORE PLAY.
          </span>
          <h1>
            Your campus.
            <br />
            Your court.
            <br />
            <em>Your next game.</em>
          </h1>
          <p>
            Find your space to move. Discover campus facilities and make your
            next great game happen.
          </p>
          <div className="auth-benefits">
            <span>
              <Check size={17} />
              Explore every sport
            </span>
            <span>
              <Check size={17} />
              Book with confidence
            </span>
            <span>
              <Check size={17} />
              Keep your plans together
            </span>
          </div>
        </div>
        <SportArt sport="BASKETBALL" large />
        <div className="auth-bottom">
          <ShieldCheck size={17} />
          Built for your university community
        </div>
      </section>
      <section className="auth-form-side">
        <div className="auth-form">
          <div className="auth-mobile-brand">
            <Brand />
          </div>
          <p className="eyebrow">WELCOME TO CAMPUS SPORT</p>
          <h2>
            {register
              ? "Make room for your next game."
              : "Good to see you again."}
          </h2>
          <p>
            {register
              ? "Create an account to get out there and play."
              : "Sign in to find your next available court."}
          </p>
          <form
            onSubmit={(e) => {
              e.preventDefault();
              setValidation("");
              const form = e.currentTarget;
              const password = String(new FormData(form).get("password"));
              if (
                register &&
                (password.length < 10 ||
                  !/\p{L}/u.test(password) ||
                  !/\p{N}/u.test(password) ||
                  new TextEncoder().encode(password).length > 72)
              ) {
                setValidation(
                  "Use at least 10 characters with a letter and digit, within 72 UTF-8 bytes.",
                );
                return;
              }
              mutation.mutate(form);
            }}
            className="form-stack"
          >
            {register && (
              <label>
                Full name
                <input
                  name="name"
                  autoComplete="name"
                  required
                  maxLength={100}
                  placeholder="Your full name"
                />
              </label>
            )}
            <label>
              Email address
              <input
                name="email"
                type="email"
                autoComplete="email"
                required
                maxLength={255}
                placeholder="you@university.edu"
              />
            </label>
            <label>
              Password
              <div className="password-field">
                <input
                  name="password"
                  aria-label="Password"
                  type={visible ? "text" : "password"}
                  autoComplete={register ? "new-password" : "current-password"}
                  required
                  maxLength={128}
                  placeholder={
                    register
                      ? "Create a strong password"
                      : "Enter your password"
                  }
                />
                <button
                  type="button"
                  className="icon-button"
                  aria-label={visible ? "Hide password" : "Show password"}
                  onClick={() => setVisible((v) => !v)}
                >
                  {visible ? <EyeOff size={18} /> : <Eye size={18} />}
                </button>
              </div>
              {register && (
                <small>
                  At least 10 characters, including a letter and a number.
                </small>
              )}
            </label>
            {register && (
              <label>
                University role
                <select name="role" defaultValue="STUDENT">
                  <option value="STUDENT">Student</option>
                  <option value="FACULTY_STAFF">Faculty / staff</option>
                </select>
              </label>
            )}
            {validation && (
              <p className="field-error" role="alert">
                {validation}
              </p>
            )}
            {mutation.error && <ErrorPanel error={mutation.error} />}
            <LoadingButton pending={mutation.isPending}>
              {register ? "Create account" : "Sign in"}
            </LoadingButton>
          </form>
          <p className="auth-switch">
            {register ? "Already part of the team?" : "New to Campus Sport?"}{" "}
            <Link to={register ? "/login" : "/register"}>
              {register ? "Sign in" : "Create an account"}
            </Link>
          </p>
          <div className="auth-security">
            <ShieldCheck size={16} />
            <span>Your account. Your campus community.</span>
          </div>
        </div>
      </section>
    </div>
  );
}
