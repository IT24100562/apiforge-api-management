import { Link } from "react-router-dom";

export default function NotFoundPage() {
  return (
    <main className="message-page">
      <section className="message-card">
        <p className="eyebrow">404</p>
        <h1>Page not found</h1>
        <p className="muted">The requested frontend route does not exist.</p>
        <Link className="text-link" to="/">Go to your portal</Link>
      </section>
    </main>
  );
}
