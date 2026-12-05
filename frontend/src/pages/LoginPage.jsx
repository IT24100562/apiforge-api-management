import { useState } from "react";
import { useLocation, useNavigate } from "react-router-dom";
import { useAuth } from "../auth/AuthContext.jsx";
import { getPortalPath } from "../auth/roles.js";

export default function LoginPage() {
  const { login } = useAuth();
  const location = useLocation();
  const navigate = useNavigate();

  const [email, setEmail] = useState("");
  const [password, setPassword] = useState("");
  const [errorMessage, setErrorMessage] = useState("");
  const [fieldErrors, setFieldErrors] = useState({});
  const [isSubmitting, setIsSubmitting] = useState(false);

  async function handleSubmit(event) {
    event.preventDefault();
    setErrorMessage("");
    setFieldErrors({});

    if (new TextEncoder().encode(password).length > 72) {
      setFieldErrors({
        password: "Password must not exceed 72 UTF-8 bytes.",
      });
      return;
    }

    setIsSubmitting(true);

    try {
      const authorities = await login(email, password);
      const requestedPath = location.state?.from?.pathname;
      const canAccessRequestedPath =
        (requestedPath === "/admin" || requestedPath?.startsWith("/admin/"))
          ? authorities.includes("ROLE_ADMIN")
          : (requestedPath === "/developer" || requestedPath?.startsWith("/developer/"))
            ? authorities.includes("ROLE_DEVELOPER")
            : false;

      const destination = canAccessRequestedPath
        ? requestedPath
        : getPortalPath(authorities) ?? "/unauthorized";

      navigate(destination, { replace: true });
    } catch (error) {
      setErrorMessage(
        error.response?.data?.message
        ?? error.message
        ?? "Unable to sign in. Please try again.",
      );

      const backendFieldErrors = error.response?.data?.fieldErrors;
      if (
        backendFieldErrors &&
        typeof backendFieldErrors === "object"
      ) {
        setFieldErrors(backendFieldErrors);
      }
    } finally {
      setIsSubmitting(false);
    }
  }

  return (
    <main className="login-page">
      <section className="login-card">
        <div className="brand-mark" aria-hidden="true">AF</div>
        <p className="eyebrow">API MANAGEMENT</p>
        <h1>Welcome to APIForge</h1>
        <p className="muted">Sign in with your APIForge account.</p>

        <form className="login-form" onSubmit={handleSubmit}>
          <label htmlFor="email">Email</label>
          <input
            autoComplete="username"
            id="email"
            maxLength={190}
            onChange={(event) => setEmail(event.target.value)}
            required
            type="email"
            value={email}
          />
          {fieldErrors.email && (
            <p className="form-error" role="alert">{fieldErrors.email}</p>
          )}

          <label htmlFor="password">Password</label>
          <input
            autoComplete="current-password"
            id="password"
            onChange={(event) => setPassword(event.target.value)}
            required
            type="password"
            value={password}
          />
          {fieldErrors.password && (
            <p className="form-error" role="alert">{fieldErrors.password}</p>
          )}

          {errorMessage && (
            <p className="form-error" role="alert">{errorMessage}</p>
          )}

          <button className="primary-button" disabled={isSubmitting} type="submit">
            {isSubmitting ? "Signing in..." : "Sign in"}
          </button>
        </form>

        <p className="login-footnote">
          Access is provided by your APIForge administrator.
        </p>
      </section>
    </main>
  );
}
