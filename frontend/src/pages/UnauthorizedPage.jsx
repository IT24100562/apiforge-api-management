import { Link } from "react-router-dom";

export default function UnauthorizedPage() {
  return (
    <main className="message-page">
      <section className="message-card">
        <p className="eyebrow">ACCESS RESTRICTED</p>
        <h1>This portal is not available for your account.</h1>
        <p className="muted">
          Your signed-in account does not have a supported portal role.
        </p>
        <Link className="text-link" to="/login">Return to sign in</Link>
      </section>
    </main>
  );
}
