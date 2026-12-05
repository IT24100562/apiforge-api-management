import { useEffect, useState } from "react";
import apiClient from "../api/apiClient.js";

function formatNumber(value) {
  return new Intl.NumberFormat().format(value ?? 0);
}

function formatDate(value) {
  if (!value) return "—";
  return new Date(value).toLocaleString();
}

function MetricCard({ label, value, detail, icon, tone }) {
  return (
    <article className="dashboard-metric">
      <div className="metric-heading">
        <span>{label}</span>
        <span className={`metric-icon ${tone}`}>{icon}</span>
      </div>
      <strong className="metric-value">{formatNumber(value)}</strong>
      <span className="metric-detail">{detail}</span>
    </article>
  );
}

export default function AdminHomePage() {
  const [summary, setSummary] = useState(null);
  const [requests, setRequests] = useState([]);
  const [loading, setLoading] = useState(true);
  const [summaryError, setSummaryError] = useState("");
  const [requestError, setRequestError] = useState("");
  const [health, setHealth] = useState(null);

  useEffect(() => {
    let active = true;

    async function loadDashboard() {
      setLoading(true);

      const [summaryResult, requestResult, healthResult] =
        await Promise.allSettled([
          apiClient.get("/api/dashboard"),
          apiClient.get("/api/logs/requests", {
            params: { page: 0, size: 6 },
          }),
          apiClient.get("/api/health"),
        ]);

      if (!active) return;

      if (summaryResult.status === "fulfilled") {
        setSummary(summaryResult.value.data);
        setSummaryError("");
      } else {
        setSummaryError("Unable to load dashboard metrics.");
      }

      if (requestResult.status === "fulfilled") {
        setRequests(requestResult.value.data?.content ?? []);
        setRequestError("");
      } else {
        setRequestError("Unable to load recent requests.");
      }

      if (healthResult.status === "fulfilled") {
        setHealth(healthResult.value.data);
      } else {
        setHealth(null);
      }

      setLoading(false);
    }

    loadDashboard();

    return () => {
      active = false;
    };
  }, []);

  const totalRequests = summary?.requestsLast24Hours ?? 0;
  const failedRequests = summary?.failedRequestsLast24Hours ?? 0;
  const successfulRequests = Math.max(0, totalRequests - failedRequests);
  const successRate = totalRequests
    ? ((successfulRequests / totalRequests) * 100).toFixed(1)
    : "0.0";

  return (
    <div className="admin-dashboard">
      <section className="dashboard-heading">
        <div>
          <p className="eyebrow">ADMIN PORTAL</p>
          <h1>Overview</h1>
          <p className="muted">
            Welcome back. Here's what's happening with your APIs.
          </p>
        </div>
        <div className="dashboard-updated">
          <span className="updated-dot" />
          {summary?.generatedAt
            ? `Updated ${formatDate(summary.generatedAt)}`
            : "Dashboard overview"}
        </div>
      </section>

      {summaryError ? (
        <div className="dashboard-alert" role="alert">
          {summaryError} Check that the backend is running and your session is valid.
        </div>
      ) : (
        <>
          <section className="dashboard-section-heading">
            <h2>Your workspace at a glance</h2>
          </section>

          <section className="dashboard-metrics">
            <MetricCard
              label="Total APIs"
              value={summary?.totalApis}
              detail={`${formatNumber(summary?.activeApis)} active APIs`}
              icon="API"
              tone="purple"
            />
            <MetricCard
              label="Total Users"
              value={summary?.totalUsers}
              detail={`${formatNumber(summary?.enabledUsers)} enabled users`}
              icon="USR"
              tone="blue"
            />
            <MetricCard
              label="Requests (24h)"
              value={summary?.requestsLast24Hours}
              detail="Recorded API requests"
              icon="REQ"
              tone="green"
            />
            <MetricCard
              label="Failed Requests (24h)"
              value={summary?.failedRequestsLast24Hours}
              detail={`${successRate}% successful request rate`}
              icon="!"
              tone="orange"
            />
          </section>

          <section className="dashboard-detail-grid">
            <div className="dashboard-main-column">
              <article className="dashboard-card traffic-card">
                <div className="dashboard-card-heading">
                  <div>
                    <h2>Request activity</h2>
                    <p>Request outcomes over the last 24 hours</p>
                  </div>
                  <span className="period-label">Last 24 hours</span>
                </div>

                {loading ? (
                  <div className="dashboard-loading">Loading request activity...</div>
                ) : (
                  <div className="activity-content">
                    <div className="activity-total">
                      <strong>{formatNumber(totalRequests)}</strong>
                      <span>Total recorded requests</span>
                    </div>

                    <div className="activity-bar" aria-label={`${successRate}% successful requests`}>
                      <span
                        className="activity-success"
                        style={{
                          width: `${totalRequests ? (successfulRequests / totalRequests) * 100 : 0}%`,
                        }}
                      />
                      <span
                        className="activity-failed"
                        style={{
                          width: `${totalRequests ? (failedRequests / totalRequests) * 100 : 0}%`,
                        }}
                      />
                    </div>

                    <div className="activity-legend">
                      <div>
                        <span className="legend-dot success-dot" />
                        <span>Successful</span>
                        <strong>{formatNumber(successfulRequests)}</strong>
                      </div>
                      <div>
                        <span className="legend-dot failed-dot" />
                        <span>Failed</span>
                        <strong>{formatNumber(failedRequests)}</strong>
                      </div>
                    </div>
                    {!totalRequests && (
                      <p className="empty-hint">No requests have been recorded in this period.</p>
                    )}
                  </div>
                )}
              </article>

              <article className="dashboard-card requests-card">
                <div className="dashboard-card-heading">
                  <div>
                    <h2>Recent requests</h2>
                    <p>Latest recorded API activity</p>
                  </div>
                  <span className="period-label">Latest 6</span>
                </div>

                {loading ? (
                  <div className="dashboard-loading">Loading recent requests...</div>
                ) : requestError ? (
                  <p className="dashboard-inline-error">{requestError}</p>
                ) : requests.length === 0 ? (
                  <p className="empty-hint">No API requests recorded yet.</p>
                ) : (
                  <div className="requests-table-wrap">
                    <table className="requests-table">
                      <thead>
                        <tr>
                          <th>Request</th>
                          <th>User</th>
                          <th>Status</th>
                          <th>Duration</th>
                          <th>Time</th>
                        </tr>
                      </thead>
                      <tbody>
                        {requests.map((request) => (
                          <tr key={request.logId}>
                            <td>
                              <div className="request-endpoint">
                                <strong>{request.httpMethod}</strong>
                                <span>{request.path}</span>
                              </div>
                            </td>
                            <td>{request.username || "—"}</td>
                            <td>
                              <span className={`request-status ${
                                request.statusCode >= 500 || request.statusCode === 429
                                  ? "status-failed"
                                  : request.statusCode >= 400
                                    ? "status-warning"
                                    : "status-success"
                              }`}>
                                {request.statusCode}
                              </span>
                            </td>
                            <td>{request.durationMs} ms</td>
                            <td>{formatDate(request.createdAt)}</td>
                          </tr>
                        ))}
                      </tbody>
                    </table>
                  </div>
                )}
              </article>
            </div>

            <aside className="dashboard-side-column">
              <article className="dashboard-card health-card">
                <div className="dashboard-card-heading">
                  <div>
                    <h2>Backend health</h2>
                    <p>Application readiness</p>
                  </div>
                </div>

                <div className="health-status">
                  <span className={`health-indicator ${health?.status === "UP" ? "is-up" : "is-down"}`} />
                  <div>
                    <strong>{health?.status === "UP" ? "Operational" : health?.status || "Unavailable"}</strong>
                    <span>{health?.application || "APIForge backend"}</span>
                  </div>
                </div>
                <p className="health-message">
                  {health?.message || "Backend health information is unavailable."}
                </p>
              </article>

              <article className="dashboard-card account-card">
                <h2>Workspace summary</h2>
                <div className="summary-row">
                  <span>Active APIs</span>
                  <strong>{formatNumber(summary?.activeApis)}</strong>
                </div>
                <div className="summary-row">
                  <span>Enabled users</span>
                  <strong>{formatNumber(summary?.enabledUsers)}</strong>
                </div>
                <div className="summary-row">
                  <span>Failed requests</span>
                  <strong>{formatNumber(summary?.failedRequestsLast24Hours)}</strong>
                </div>
                <div className="summary-row">
                  <span>Successful rate</span>
                  <strong>{successRate}%</strong>
                </div>
              </article>
            </aside>
          </section>
        </>
      )}
    </div>
  );
}
