import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import apiClient from "../api/apiClient";

const PAGE_SIZE = 20;

function formatDate(value) {
  if (!value) return "—";
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? "—" : date.toLocaleString();
}

function getErrorMessage(error) {
  return error.response?.data?.message || error.message || "Unable to load subscriptions.";
}

export default function AdminSubscriptionsPage() {
  const [page, setPage] = useState(0);
  const [subscriptionPage, setSubscriptionPage] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    let active = true;
    setLoading(true);
    setError("");
    apiClient.get("/api/subscriptions", { params: { page, size: PAGE_SIZE } })
      .then(({ data }) => {
        if (!Array.isArray(data?.content)) {
          throw new Error("The subscriptions response was not in the expected format.");
        }
        if (active) setSubscriptionPage(data);
      })
      .catch((requestError) => {
        if (active) setError(getErrorMessage(requestError));
      })
      .finally(() => {
        if (active) setLoading(false);
      });
    return () => {
      active = false;
    };
  }, [page]);

  const rows = subscriptionPage?.content || [];

  return (
    <div className="admin-resource-page">
      <header className="admin-resource-header">
        <div>
          <p className="admin-eyebrow">Administration</p>
          <h1>Subscription Management</h1>
          <p>Review subscription requests, inspect their details, and manage approved plans.</p>
        </div>
      </header>

      <section className="admin-panel" aria-labelledby="admin-subscriptions-title">
        <div className="admin-panel-heading">
          <div>
            <h2 id="admin-subscriptions-title">Subscriptions</h2>
            <p>{subscriptionPage ? `${subscriptionPage.totalElements} total` : "All subscription requests"}</p>
          </div>
        </div>
        {error && <div className="admin-alert admin-alert--error" role="alert">{error}</div>}
        {loading ? (
          <p className="admin-state-message" role="status">Loading subscriptions…</p>
        ) : !error && rows.length === 0 ? (
          <p className="admin-state-message">No subscriptions were found.</p>
        ) : !error ? (
          <div className="admin-table-scroll">
            <table className="admin-data-table">
              <thead>
                <tr>
                  <th scope="col">Subscription</th>
                  <th scope="col">Developer ID</th>
                  <th scope="col">API</th>
                  <th scope="col">Status</th>
                  <th scope="col">Plan</th>
                  <th scope="col">Requested</th>
                  <th scope="col">Action</th>
                </tr>
              </thead>
              <tbody>
                {rows.map((subscription) => (
                  <tr key={subscription.subscriptionId}>
                    <td>#{subscription.subscriptionId}</td>
                    <td>{subscription.developerId}</td>
                    <td>{subscription.apiName || `API ${subscription.apiId}`}</td>
                    <td>
                      <span className={`admin-status-badge admin-status--${String(subscription.status || "").toLowerCase()}`}>
                        {subscription.status || "Unknown"}
                      </span>
                    </td>
                    <td>{subscription.plan?.name || "—"}</td>
                    <td>{formatDate(subscription.createdAt)}</td>
                    <td><Link className="admin-text-link" to={`/admin/subscriptions/${subscription.subscriptionId}`}>View details</Link></td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : null}
        {!loading && !error && subscriptionPage && subscriptionPage.totalPages > 1 && (
          <nav className="admin-pagination" aria-label="Subscription pagination">
            <button
              className="admin-secondary-button"
              type="button"
              disabled={subscriptionPage.first}
              onClick={() => setPage((current) => Math.max(0, current - 1))}
            >
              Previous
            </button>
            <span>Page {subscriptionPage.number + 1} of {subscriptionPage.totalPages}</span>
            <button
              className="admin-secondary-button"
              type="button"
              disabled={subscriptionPage.last}
              onClick={() => setPage((current) => current + 1)}
            >
              Next
            </button>
          </nav>
        )}
      </section>
    </div>
  );
}
