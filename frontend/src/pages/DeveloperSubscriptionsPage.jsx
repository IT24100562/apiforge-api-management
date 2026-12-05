import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import apiClient from "../api/apiClient.js";

const PAGE_SIZE = 20;
const MAX_API_ID = "9223372036854775807";

function isValidApiId(apiId) {
  return /^[1-9]\d{0,18}$/.test(apiId)
    && (apiId.length < MAX_API_ID.length || apiId <= MAX_API_ID);
}

function isSubscriptionPage(data) {
  return Boolean(
    data
    && Array.isArray(data.content)
    && Number.isFinite(data.totalElements)
    && Number.isInteger(data.totalPages)
    && Number.isInteger(data.number)
    && typeof data.first === "boolean"
    && typeof data.last === "boolean"
    && typeof data.empty === "boolean",
  );
}

function formatNumber(value) {
  return Number.isFinite(value) ? new Intl.NumberFormat().format(value) : "—";
}

function formatDate(value) {
  if (!value) {
    return "—";
  }

  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? "—" : date.toLocaleString();
}

function getErrorMessage(error, fallback) {
  const message = error?.response?.data?.message;
  return typeof message === "string" && message.trim() ? message : fallback;
}

function subscriptionTone(status) {
  switch (status) {
    case "PENDING":
      return "is-pending";
    case "APPROVED":
      return "is-approved";
    case "REJECTED":
      return "is-rejected";
    case "CANCELLED":
      return "is-cancelled";
    default:
      return "is-unknown";
  }
}

function SubscriptionCard({ subscription, cancelling, onCancel }) {
  return (
    <article className="subscription-card">
      <header className="subscription-card-heading">
        <div>
          <h3>{subscription.apiName || "—"}</h3>
          <span className="subscription-id">Subscription #{subscription.subscriptionId}</span>
        </div>
        <span className={`subscription-status-badge ${subscriptionTone(subscription.status)}`}>
          {subscription.status || "—"}
        </span>
      </header>

      <dl className="subscription-details">
        <div>
          <dt>Plan</dt>
          <dd>{subscription.plan?.name || "—"}</dd>
        </div>
        <div>
          <dt>Daily request limit</dt>
          <dd>
            {subscription.plan
              ? formatNumber(subscription.plan.dailyRequestLimit)
              : "—"}
          </dd>
        </div>
        <div>
          <dt>Requested</dt>
          <dd>{formatDate(subscription.createdAt)}</dd>
        </div>
        <div>
          <dt>Reviewed</dt>
          <dd>{formatDate(subscription.reviewedAt)}</dd>
        </div>
      </dl>

      {subscription.rejectionReason && (
        <p className="subscription-rejection">
          <strong>Rejection reason:</strong> {subscription.rejectionReason}
        </p>
      )}

      {subscription.status === "PENDING" && (
        <button
          className="subscription-cancel-button"
          disabled={cancelling}
          onClick={() => onCancel(subscription)}
          type="button"
        >
          {cancelling ? "Cancelling..." : "Cancel request"}
        </button>
      )}
    </article>
  );
}

export default function DeveloperSubscriptionsPage() {
  const [plans, setPlans] = useState(null);
  const [plansLoading, setPlansLoading] = useState(true);
  const [plansError, setPlansError] = useState("");
  const [subscriptions, setSubscriptions] = useState(null);
  const [subscriptionsLoading, setSubscriptionsLoading] = useState(true);
  const [subscriptionsError, setSubscriptionsError] = useState("");
  const [page, setPage] = useState(0);
  const [refreshVersion, setRefreshVersion] = useState(0);
  const [apiId, setApiId] = useState("");
  const [requestLoading, setRequestLoading] = useState(false);
  const [requestError, setRequestError] = useState("");
  const [requestSuccess, setRequestSuccess] = useState("");
  const [cancellingId, setCancellingId] = useState(null);
  const [actionError, setActionError] = useState("");

  useEffect(() => {
    let active = true;

    async function loadPlans() {
      setPlansLoading(true);
      setPlansError("");
      try {
        const response = await apiClient.get("/api/plans");
        if (!Array.isArray(response.data)) {
          throw new Error("The plans response was invalid.");
        }
        if (active) {
          setPlans(response.data);
        }
      } catch {
        if (active) {
          setPlans(null);
          setPlansError("Unable to load available plans.");
        }
      } finally {
        if (active) {
          setPlansLoading(false);
        }
      }
    }

    loadPlans();
    return () => {
      active = false;
    };
  }, []);

  useEffect(() => {
    let active = true;

    async function loadSubscriptions() {
      setSubscriptionsLoading(true);
      setSubscriptionsError("");
      try {
        const response = await apiClient.get("/api/subscriptions", {
          params: { page, size: PAGE_SIZE },
        });
        if (!isSubscriptionPage(response.data)) {
          throw new Error("The subscriptions response was invalid.");
        }
        if (active) {
          setSubscriptions(response.data);
        }
      } catch {
        if (active) {
          setSubscriptions(null);
          setSubscriptionsError("Unable to load your subscriptions.");
        }
      } finally {
        if (active) {
          setSubscriptionsLoading(false);
        }
      }
    }

    loadSubscriptions();
    return () => {
      active = false;
    };
  }, [page, refreshVersion]);

  async function handleRequest(event) {
    event.preventDefault();
    setRequestError("");
    setRequestSuccess("");
    setActionError("");

    const requestedApiId = apiId.trim();
    if (!isValidApiId(requestedApiId)) {
      setRequestError("Enter a positive API ID from the catalog.");
      return;
    }

    setRequestLoading(true);
    try {
      const response = await apiClient.post(
        `/api/apis/${encodeURIComponent(requestedApiId)}/subscriptions`,
      );
      const name = response.data?.apiName || `API ${requestedApiId}`;
      const status = response.data?.status;
      setRequestSuccess(
        `Subscription request submitted for ${name}${status ? ` (${status})` : ""}.`,
      );
      setApiId("");
      setPage(0);
      setRefreshVersion((version) => version + 1);
    } catch (error) {
      setRequestError(getErrorMessage(error, "Unable to request this subscription."));
    } finally {
      setRequestLoading(false);
    }
  }

  async function handleCancel(subscription) {
    if (subscription.status !== "PENDING") {
      return;
    }
    if (!window.confirm(`Cancel the subscription request for "${subscription.apiName}"?`)) {
      return;
    }

    setActionError("");
    setCancellingId(subscription.subscriptionId);
    try {
      await apiClient.delete(`/api/subscriptions/${subscription.subscriptionId}`);
      setRefreshVersion((version) => version + 1);
    } catch (error) {
      setActionError(getErrorMessage(error, "Unable to cancel this subscription."));
    } finally {
      setCancellingId(null);
    }
  }

  const availablePlans = plans?.filter((plan) => plan.active) ?? [];

  return (
    <div className="developer-resource-page">
      <header className="developer-resource-heading">
        <div>
          <p className="eyebrow">DEVELOPER PORTAL</p>
          <h1>Subscription Management</h1>
          <p className="muted">Review available plans and manage your API requests.</p>
        </div>
      </header>

      <section className="dashboard-card subscription-request-card" aria-labelledby="request-subscription-heading">
        <div className="dashboard-card-heading">
          <div>
            <h2 id="request-subscription-heading">Request a subscription</h2>
            <p>
              Enter an API ID from the <Link to="/developer/apis">API Catalog</Link>.
              Plans are assigned during approval; this request does not select a plan.
            </p>
          </div>
        </div>
        <form className="subscription-request-form" onSubmit={handleRequest}>
          <div>
            <label htmlFor="subscription-api-id">API ID</label>
            <input
              autoComplete="off"
              id="subscription-api-id"
              inputMode="numeric"
              maxLength={19}
              onChange={(event) => setApiId(event.target.value)}
              pattern="[1-9][0-9]*"
              placeholder="For example, 12"
              required
              value={apiId}
            />
          </div>
          <button className="primary-button" disabled={requestLoading} type="submit">
            {requestLoading ? "Submitting..." : "Request subscription"}
          </button>
        </form>
        {requestError && <p className="dashboard-inline-error" role="alert">{requestError}</p>}
        {requestSuccess && <p className="subscription-success" role="status">{requestSuccess}</p>}
      </section>

      <section className="subscription-plans-section" aria-labelledby="available-plans-heading">
        <div className="dashboard-section-heading">
          <h2 id="available-plans-heading">Available plans</h2>
        </div>
        {plansLoading ? (
          <p className="dashboard-loading" role="status">Loading plans...</p>
        ) : plansError ? (
          <p className="dashboard-inline-error" role="alert">{plansError}</p>
        ) : availablePlans.length === 0 ? (
          <p className="empty-hint">No active plans are currently available.</p>
        ) : (
          <ul className="subscription-plan-grid">
            {availablePlans.map((plan) => (
              <li key={plan.id}>
                <article className="subscription-plan-card">
                  <span className="plan-code">{plan.code || "—"}</span>
                  <h3>{plan.name || "—"}</h3>
                  <p>{plan.description || "—"}</p>
                  <div className="plan-limit">
                    <strong>{formatNumber(plan.dailyRequestLimit)}</strong>
                    <span>daily requests</span>
                  </div>
                </article>
              </li>
            ))}
          </ul>
        )}
      </section>

      <section className="dashboard-card subscription-list-card" aria-labelledby="my-subscriptions-heading">
        <div className="dashboard-card-heading">
          <div>
            <h2 id="my-subscriptions-heading">My subscriptions</h2>
            <p>
              {!subscriptionsLoading && !subscriptionsError && subscriptions
                ? `Showing ${subscriptions.content.length} of ${formatNumber(subscriptions.totalElements)} subscriptions`
                : "Your API subscription requests and their current status"}
            </p>
          </div>
        </div>

        {actionError && <p className="dashboard-inline-error" role="alert">{actionError}</p>}
        {subscriptionsLoading ? (
          <p className="dashboard-loading" role="status">Loading subscriptions...</p>
        ) : subscriptionsError ? (
          <p className="dashboard-inline-error" role="alert">{subscriptionsError}</p>
        ) : subscriptions.empty || subscriptions.content.length === 0 ? (
          <p className="empty-hint">You have not requested any subscriptions.</p>
        ) : (
          <ul className="subscription-list">
            {subscriptions.content.map((subscription) => (
              <li key={subscription.subscriptionId}>
                <SubscriptionCard
                  cancelling={cancellingId === subscription.subscriptionId}
                  onCancel={handleCancel}
                  subscription={subscription}
                />
              </li>
            ))}
          </ul>
        )}

        {!subscriptionsLoading
          && !subscriptionsError
          && subscriptions
          && subscriptions.totalPages > 1 && (
            <nav className="catalog-pagination" aria-label="Subscription pages">
              <button
                className="catalog-page-button"
                disabled={subscriptions.first}
                onClick={() => setPage(Math.max(0, subscriptions.number - 1))}
                type="button"
              >
                Previous
              </button>
              <span aria-live="polite">
                Page {subscriptions.number + 1} of {subscriptions.totalPages}
              </span>
              <button
                className="catalog-page-button"
                disabled={subscriptions.last}
                onClick={() => setPage(subscriptions.number + 1)}
                type="button"
              >
                Next
              </button>
            </nav>
          )}
      </section>
    </div>
  );
}
