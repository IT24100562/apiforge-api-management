import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import apiClient from "../api/apiClient";

function formatDate(value) {
  if (!value) return "—";
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? "—" : date.toLocaleString();
}

function getErrorMessage(error) {
  return error.response?.data?.message || error.message || "Unable to load plans.";
}

export default function AdminPlansPage() {
  const [plans, setPlans] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [actionError, setActionError] = useState("");
  const [actionLoadingId, setActionLoadingId] = useState(null);

  async function loadPlans() {
    setLoading(true);
    setError("");
    try {
      const { data } = await apiClient.get("/api/plans");
      if (!Array.isArray(data)) throw new Error("The plans response was not in the expected format.");
      setPlans(data);
    } catch (requestError) {
      setError(getErrorMessage(requestError));
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    loadPlans();
  }, []);

  async function togglePlan(plan) {
    const nextActive = !plan.active;
    const message = nextActive
      ? `Activate ${plan.name}?`
      : `Deactivate ${plan.name}? Existing subscriptions are not changed.`;
    if (!window.confirm(message)) return;
    setActionLoadingId(plan.id);
    setActionError("");
    try {
      const { data } = await apiClient.patch(`/api/plans/${plan.id}/activation`, { active: nextActive });
      setPlans((current) => current.map((item) => item.id === plan.id ? data : item));
    } catch (requestError) {
      setActionError(getErrorMessage(requestError));
    } finally {
      setActionLoadingId(null);
    }
  }

  return (
    <div className="admin-resource-page">
      <header className="admin-resource-header">
        <div>
          <p className="admin-eyebrow">Administration</p>
          <h1>Plans Management</h1>
          <p>Manage supported plan definitions and their activation state.</p>
        </div>
        <Link className="admin-primary-button" to="/admin/plans/new">Create plan</Link>
      </header>

      <section className="admin-panel" aria-labelledby="admin-plans-title">
        <div className="admin-panel-heading">
          <div><h2 id="admin-plans-title">Plans</h2><p>{plans.length} returned plans</p></div>
        </div>
        {error && <div className="admin-alert admin-alert--error" role="alert">{error}</div>}
        {actionError && <div className="admin-alert admin-alert--error" role="alert">{actionError}</div>}
        {loading ? (
          <p className="admin-state-message" role="status">Loading plans…</p>
        ) : !error && plans.length === 0 ? (
          <p className="admin-state-message">No plans were found.</p>
        ) : !error ? (
          <div className="admin-table-scroll">
            <table className="admin-data-table">
              <thead>
                <tr>
                  <th scope="col">Plan</th>
                  <th scope="col">Code</th>
                  <th scope="col">Daily request limit</th>
                  <th scope="col">Status</th>
                  <th scope="col">Updated</th>
                  <th scope="col">Actions</th>
                </tr>
              </thead>
              <tbody>
                {plans.map((plan) => (
                  <tr key={plan.id}>
                    <td>
                      <strong>{plan.name}</strong>
                      <span className="admin-table-secondary">{plan.description || "No description"}</span>
                    </td>
                    <td><span className="admin-method-badge">{plan.code}</span></td>
                    <td>{plan.dailyRequestLimit}</td>
                    <td><span className={`admin-status-badge ${plan.active ? "admin-status--active" : "admin-status--inactive"}`}>{plan.active ? "Active" : "Inactive"}</span></td>
                    <td>{formatDate(plan.updatedAt)}</td>
                    <td>
                      <div className="admin-row-actions">
                        <Link className="admin-text-link" to={`/admin/plans/${plan.id}/edit`}>Edit</Link>
                        <button
                          className="admin-text-button"
                          type="button"
                          disabled={actionLoadingId === plan.id}
                          onClick={() => togglePlan(plan)}
                        >
                          {actionLoadingId === plan.id ? "Updating…" : plan.active ? "Deactivate" : "Activate"}
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : null}
      </section>
    </div>
  );
}
