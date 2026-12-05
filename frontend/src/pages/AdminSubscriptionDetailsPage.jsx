import { useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import apiClient from "../api/apiClient";

function formatDate(value) {
  if (!value) return "—";
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? "—" : date.toLocaleString();
}

function getErrorMessage(error) {
  return error.response?.data?.message || error.message || "Unable to load subscription details.";
}

function isValidId(value) {
  return /^\d+$/.test(value || "") && Number.isSafeInteger(Number(value)) && Number(value) > 0;
}

export default function AdminSubscriptionDetailsPage() {
  const { subscriptionId } = useParams();
  const [subscription, setSubscription] = useState(null);
  const [plans, setPlans] = useState([]);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [plansError, setPlansError] = useState("");
  const [actionError, setActionError] = useState("");
  const [actionMessage, setActionMessage] = useState("");
  const [actionLoading, setActionLoading] = useState(false);
  const [rejectionReason, setRejectionReason] = useState("");
  const [selectedPlanId, setSelectedPlanId] = useState("");

  useEffect(() => {
    let active = true;
    if (!isValidId(subscriptionId)) {
      setLoading(false);
      setError("Enter a valid subscription ID.");
      return undefined;
    }

    setLoading(true);
    setError("");
    setPlansError("");
    Promise.allSettled([
      apiClient.get(`/api/subscriptions/${subscriptionId}`),
      apiClient.get("/api/plans"),
    ]).then(([subscriptionResult, plansResult]) => {
      if (!active) return;
      if (subscriptionResult.status === "fulfilled") {
        setSubscription(subscriptionResult.value.data);
      } else {
        setError(getErrorMessage(subscriptionResult.reason));
      }
      if (plansResult.status === "fulfilled" && Array.isArray(plansResult.value.data)) {
        setPlans(plansResult.value.data);
      } else if (plansResult.status === "rejected") {
        setPlansError(getErrorMessage(plansResult.reason));
      } else {
        setPlansError("The plans response was not in the expected format.");
      }
    }).finally(() => {
      if (active) setLoading(false);
    });

    return () => {
      active = false;
    };
  }, [subscriptionId]);

  async function review(status) {
    const reason = rejectionReason.trim();
    if (status === "REJECTED" && (!reason || reason.length > 500)) {
      setActionError("A rejection reason is required and must be 500 characters or fewer.");
      return;
    }
    const confirmation = status === "APPROVED"
      ? "Approve this subscription request?"
      : "Reject this subscription request?";
    if (!window.confirm(confirmation)) return;

    setActionLoading(true);
    setActionError("");
    setActionMessage("");
    try {
      const payload = status === "REJECTED"
        ? { status, rejectionReason: reason }
        : { status };
      const { data } = await apiClient.patch(`/api/subscriptions/${subscriptionId}/review`, payload);
      setSubscription(data);
      setActionMessage(status === "APPROVED" ? "Subscription approved." : "Subscription rejected.");
    } catch (requestError) {
      setActionError(getErrorMessage(requestError));
    } finally {
      setActionLoading(false);
    }
  }

  async function assignPlan(event) {
    event.preventDefault();
    const planId = Number(selectedPlanId);
    if (!Number.isSafeInteger(planId) || planId <= 0) {
      setActionError("Select an active plan.");
      return;
    }
    setActionLoading(true);
    setActionError("");
    setActionMessage("");
    try {
      const { data } = await apiClient.put(`/api/subscriptions/${subscriptionId}/plan`, { planId });
      setSubscription(data);
      setActionMessage("Plan assigned.");
    } catch (requestError) {
      setActionError(getErrorMessage(requestError));
    } finally {
      setActionLoading(false);
    }
  }

  const activePlans = plans.filter((plan) => plan.active);

  return (
    <div className="admin-resource-page">
      <header className="admin-resource-header">
        <div>
          <p className="admin-eyebrow">Subscription Management</p>
          <h1>Subscription Details</h1>
          <p>Review the request and use only supported review and plan actions.</p>
        </div>
        <Link className="admin-secondary-button" to="/admin/subscriptions">Back to Subscriptions</Link>
      </header>
      {loading ? (
        <section className="admin-panel"><p className="admin-state-message" role="status">Loading subscription…</p></section>
      ) : error ? (
        <section className="admin-panel"><div className="admin-alert admin-alert--error" role="alert">{error}</div></section>
      ) : subscription ? (
        <div className="admin-resource-stack">
          <section className="admin-panel admin-detail-panel" aria-labelledby="admin-subscription-title">
            <div className="admin-panel-heading">
              <div>
                <h2 id="admin-subscription-title">{subscription.apiName || `API ${subscription.apiId}`}</h2>
                <p>Subscription ID {subscription.subscriptionId}</p>
              </div>
              <span className={`admin-status-badge admin-status--${String(subscription.status || "").toLowerCase()}`}>
                {subscription.status || "Unknown"}
              </span>
            </div>
            <dl className="admin-detail-grid">
              <div><dt>Developer ID</dt><dd>{subscription.developerId}</dd></div>
              <div><dt>API ID</dt><dd>{subscription.apiId}</dd></div>
              <div><dt>Requested</dt><dd>{formatDate(subscription.createdAt)}</dd></div>
              <div><dt>Reviewed</dt><dd>{formatDate(subscription.reviewedAt)}</dd></div>
              <div><dt>Reviewed by</dt><dd>{subscription.reviewedById ?? "—"}</dd></div>
              <div><dt>Current plan</dt><dd>{subscription.plan?.name || "—"}</dd></div>
              <div><dt>Daily request limit</dt><dd>{subscription.plan?.dailyRequestLimit ?? "—"}</dd></div>
              {subscription.rejectionReason && (
                <div className="admin-detail-grid-wide"><dt>Rejection reason</dt><dd>{subscription.rejectionReason}</dd></div>
              )}
            </dl>
          </section>

          {actionError && <div className="admin-alert admin-alert--error" role="alert">{actionError}</div>}
          {actionMessage && <div className="admin-alert admin-alert--success" role="status">{actionMessage}</div>}

          {subscription.status === "PENDING" && (
            <section className="admin-panel" aria-labelledby="admin-review-title">
              <h2 id="admin-review-title">Review request</h2>
              <div className="admin-form-actions">
                <button
                  className="admin-primary-button"
                  type="button"
                  disabled={actionLoading}
                  onClick={() => review("APPROVED")}
                >
                  {actionLoading ? "Saving…" : "Approve"}
                </button>
              </div>
              <form className="admin-form admin-form--compact" onSubmit={(event) => {
                event.preventDefault();
                review("REJECTED");
              }}>
                <label>
                  <span>Rejection reason (required, up to 500 characters)</span>
                  <textarea
                    rows="3"
                    maxLength="500"
                    value={rejectionReason}
                    onChange={(event) => setRejectionReason(event.target.value)}
                  />
                </label>
                <button className="admin-danger-button" type="submit" disabled={actionLoading}>
                  Reject request
                </button>
              </form>
            </section>
          )}

          {subscription.status === "APPROVED" && (
            <section className="admin-panel" aria-labelledby="admin-plan-assignment-title">
              <h2 id="admin-plan-assignment-title">Assign plan</h2>
              {plansError ? (
                <div className="admin-alert admin-alert--error" role="alert">{plansError}</div>
              ) : (
                <form className="admin-form admin-form--compact" onSubmit={assignPlan}>
                  <label>
                    <span>Active plan</span>
                    <select value={selectedPlanId} onChange={(event) => setSelectedPlanId(event.target.value)} required>
                      <option value="">Select a plan</option>
                      {activePlans.map((plan) => (
                        <option key={plan.id} value={plan.id}>
                          {plan.name} · {plan.dailyRequestLimit} requests/day
                        </option>
                      ))}
                    </select>
                  </label>
                  {activePlans.length === 0 && <p className="admin-inline-note">No active plans are available.</p>}
                  <button className="admin-primary-button" type="submit" disabled={actionLoading || activePlans.length === 0}>
                    {actionLoading ? "Saving…" : "Assign plan"}
                  </button>
                </form>
              )}
            </section>
          )}
        </div>
      ) : null}
    </div>
  );
}
