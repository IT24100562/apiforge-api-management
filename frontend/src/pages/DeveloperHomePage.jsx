import { useEffect, useState } from "react";
import apiClient from "../api/apiClient.js";

const initialDashboardData = {
  apis: { items: null, totalElements: null, loading: true, error: false },
  apiKeys: { items: null, loading: true, error: false },
  subscriptions: { items: null, totalElements: null, loading: true, error: false },
};

function readPageResult(result) {
  if (result.status !== "fulfilled") {
    return { items: null, totalElements: null, error: true };
  }

  const page = result.value.data;
  if (
    !Array.isArray(page?.content)
    || !Number.isFinite(page.totalElements)
  ) {
    return { items: null, totalElements: null, error: true };
  }

  return {
    items: page.content,
    totalElements: page.totalElements,
    error: false,
  };
}

function readListResult(result) {
  if (result.status !== "fulfilled" || !Array.isArray(result.value.data)) {
    return { items: null, error: true };
  }

  return { items: result.value.data, error: false };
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

function statusTone(status) {
  switch (String(status ?? "").toUpperCase()) {
    case "PUBLISHED":
    case "APPROVED":
      return "is-positive";
    case "PENDING":
    case "DEPRECATED":
      return "is-pending";
    case "REJECTED":
    case "RETIRED":
      return "is-negative";
    case "DRAFT":
    case "CANCELLED":
      return "is-neutral";
    default:
      return "is-neutral";
  }
}

function StatusBadge({ status }) {
  const label = status || "—";

  return (
    <span className={`developer-status-badge ${statusTone(status)}`}>
      {label}
    </span>
  );
}

function MetricCard({ label, value, detail, icon, tone }) {
  return (
    <article className="dashboard-metric">
      <div className="metric-heading">
        <span>{label}</span>
        <span className={`metric-icon ${tone}`} aria-hidden="true">{icon}</span>
      </div>
      <strong className="metric-value">{value}</strong>
      <span className="metric-detail">{detail}</span>
    </article>
  );
}

function SectionMessage({ loading, error, empty, loadingLabel, emptyLabel }) {
  if (loading) {
    return <p className="dashboard-loading" role="status">{loadingLabel}</p>;
  }

  if (error) {
    return (
      <p className="dashboard-inline-error" role="alert">
        This section could not be loaded. Please try again later.
      </p>
    );
  }

  if (empty) {
    return <p className="empty-hint">{emptyLabel}</p>;
  }

  return null;
}

function metricValue(section, value) {
  if (section.loading) {
    return "…";
  }
  return section.error ? "—" : formatNumber(value);
}

function metricDetail(section, loadedDetail) {
  if (section.loading) {
    return "Loading...";
  }
  return section.error ? "Unavailable" : loadedDetail;
}

export default function DeveloperHomePage() {
  const [dashboardData, setDashboardData] = useState(initialDashboardData);
  const { apis, apiKeys, subscriptions } = dashboardData;

  useEffect(() => {
    let active = true;

    async function loadDashboard() {
      const [apisResult, apiKeysResult, subscriptionsResult] =
        await Promise.allSettled([
          apiClient.get("/api/apis", { params: { page: 0, size: 6 } }),
          apiClient.get("/api/api-keys"),
          apiClient.get("/api/subscriptions", { params: { page: 0, size: 20 } }),
        ]);

      if (!active) {
        return;
      }

      const apiData = readPageResult(apisResult);
      const apiKeyData = readListResult(apiKeysResult);
      const subscriptionData = readPageResult(subscriptionsResult);

      setDashboardData({
        apis: { ...apiData, loading: false },
        apiKeys: { ...apiKeyData, loading: false },
        subscriptions: { ...subscriptionData, loading: false },
      });
    }

    loadDashboard();

    return () => {
      active = false;
    };
  }, []);

  const approvedSubscriptions = subscriptions.items?.filter(
    (subscription) => subscription.status === "APPROVED",
  ).length;
  const pendingSubscriptions = subscriptions.items?.filter(
    (subscription) => subscription.status === "PENDING",
  ).length;

  return (
    <div className="developer-dashboard">
      <header className="dashboard-heading">
        <div>
          <p className="eyebrow">DEVELOPER PORTAL</p>
          <h1>Overview</h1>
          <p className="muted">Your API catalog, access keys, and subscriptions.</p>
        </div>
      </header>

      <section className="dashboard-metrics" aria-label="Developer dashboard metrics">
        <MetricCard
          label="Total APIs"
          value={metricValue(apis, apis.totalElements)}
          detail={metricDetail(apis, "In the API catalog")}
          icon="API"
          tone="purple"
        />
        <MetricCard
          label="My API Keys"
          value={metricValue(apiKeys, apiKeys.items?.length)}
          detail={metricDetail(apiKeys, "Keys in your account")}
          icon="KEY"
          tone="blue"
        />
        <MetricCard
          label="Approved Subscriptions"
          value={metricValue(subscriptions, approvedSubscriptions)}
          detail={metricDetail(subscriptions, "Among loaded subscriptions")}
          icon="✓"
          tone="green"
        />
        <MetricCard
          label="Pending Requests"
          value={metricValue(subscriptions, pendingSubscriptions)}
          detail={metricDetail(subscriptions, "Among loaded subscriptions")}
          icon="..."
          tone="orange"
        />
      </section>

      <div className="developer-dashboard-grid">
        <section
          className="dashboard-card developer-dashboard-card"
          aria-labelledby="developer-catalog-heading"
          aria-busy={apis.loading}
        >
          <div className="dashboard-card-heading">
            <div>
              <h2 id="developer-catalog-heading">API catalog</h2>
              <p>Preview of APIs available in the catalog</p>
            </div>
            <span className="period-label">Latest 6</span>
          </div>

          <SectionMessage
            loading={apis.loading}
            error={apis.error}
            empty={!apis.loading && !apis.error && apis.items?.length === 0}
            loadingLabel="Loading API catalog..."
            emptyLabel="No APIs are available in the catalog."
          />

          {!apis.loading && !apis.error && apis.items?.length > 0 && (
            <div className="developer-table-wrap">
              <table className="requests-table developer-data-table">
                <caption className="visually-hidden">API catalog preview</caption>
                <thead>
                  <tr>
                    <th scope="col">Name</th>
                    <th scope="col">Method</th>
                    <th scope="col">Lifecycle</th>
                  </tr>
                </thead>
                <tbody>
                  {apis.items.map((api, index) => (
                    <tr key={api.apiId ?? `${api.name}-${index}`}>
                      <td>{api.name || "—"}</td>
                      <td>{api.httpMethod || "—"}</td>
                      <td><StatusBadge status={api.lifecycleStatus} /></td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>

        <section
          className="dashboard-card developer-dashboard-card"
          aria-labelledby="developer-subscriptions-heading"
          aria-busy={subscriptions.loading}
        >
          <div className="dashboard-card-heading">
            <div>
              <h2 id="developer-subscriptions-heading">My subscriptions</h2>
              <p>
                {subscriptions.loading || subscriptions.error
                  ? "Your API subscription requests"
                  : `Showing ${subscriptions.items.length} of ${formatNumber(subscriptions.totalElements)} subscriptions`}
              </p>
            </div>
            <span className="period-label">Latest 20</span>
          </div>

          <SectionMessage
            loading={subscriptions.loading}
            error={subscriptions.error}
            empty={
              !subscriptions.loading
              && !subscriptions.error
              && subscriptions.items?.length === 0
            }
            loadingLabel="Loading subscriptions..."
            emptyLabel="You have no API subscriptions yet."
          />

          {!subscriptions.loading
            && !subscriptions.error
            && subscriptions.items?.length > 0 && (
              <div className="developer-table-wrap">
                <table className="requests-table developer-data-table">
                  <caption className="visually-hidden">My API subscriptions</caption>
                  <thead>
                    <tr>
                      <th scope="col">API</th>
                      <th scope="col">Status</th>
                      <th scope="col">Plan</th>
                      <th scope="col">Daily limit</th>
                    </tr>
                  </thead>
                  <tbody>
                    {subscriptions.items.map((subscription, index) => (
                      <tr key={subscription.subscriptionId ?? index}>
                        <td>{subscription.apiName || "—"}</td>
                        <td><StatusBadge status={subscription.status} /></td>
                        <td>{subscription.plan?.name || "—"}</td>
                        <td>
                          {subscription.plan
                            ? formatNumber(subscription.plan.dailyRequestLimit)
                            : "—"}
                        </td>
                      </tr>
                    ))}
                  </tbody>
                </table>
              </div>
            )}
        </section>

        <section
          className="dashboard-card developer-dashboard-card developer-api-keys-card"
          aria-labelledby="developer-keys-heading"
          aria-busy={apiKeys.loading}
        >
          <div className="dashboard-card-heading">
            <div>
              <h2 id="developer-keys-heading">My API keys</h2>
              <p>Key details and lifecycle dates. Secret values are never shown.</p>
            </div>
          </div>

          <SectionMessage
            loading={apiKeys.loading}
            error={apiKeys.error}
            empty={!apiKeys.loading && !apiKeys.error && apiKeys.items?.length === 0}
            loadingLabel="Loading API keys..."
            emptyLabel="You have no API keys yet."
          />

          {!apiKeys.loading && !apiKeys.error && apiKeys.items?.length > 0 && (
            <div className="developer-table-wrap">
              <table className="requests-table developer-data-table developer-key-table">
                <caption className="visually-hidden">My API key dates</caption>
                <thead>
                  <tr>
                    <th scope="col">Name</th>
                    <th scope="col">Created</th>
                    <th scope="col">Expires</th>
                    <th scope="col">Revoked</th>
                  </tr>
                </thead>
                <tbody>
                  {apiKeys.items.map((apiKey, index) => (
                    <tr key={apiKey.apiKeyId ?? index}>
                      <td>{apiKey.name || "—"}</td>
                      <td>{formatDate(apiKey.createdAt)}</td>
                      <td>{formatDate(apiKey.expiresAt)}</td>
                      <td>{formatDate(apiKey.revokedAt)}</td>
                    </tr>
                  ))}
                </tbody>
              </table>
            </div>
          )}
        </section>
      </div>
    </div>
  );
}
