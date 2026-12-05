import { useEffect, useState } from "react";
import apiClient from "../api/apiClient";

const PAGE_SIZE = 20;

function formatDate(value) {
  if (!value) return "—";
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? "—" : date.toLocaleString();
}

function getErrorMessage(error) {
  return error.response?.data?.message || error.message || "Unable to load logs.";
}

function Pagination({ label, data, page, setPage }) {
  if (!data || data.totalPages <= 1) return null;
  return (
    <nav className="admin-pagination" aria-label={`${label} pagination`}>
      <button className="admin-secondary-button" type="button" disabled={data.first} onClick={() => setPage((current) => Math.max(0, current - 1))}>Previous</button>
      <span>Page {data.number + 1} of {data.totalPages}</span>
      <button className="admin-secondary-button" type="button" disabled={data.last} onClick={() => setPage((current) => current + 1)}>Next</button>
    </nav>
  );
}

function useLogPage(path, page) {
  const [data, setData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    let active = true;
    setLoading(true);
    setError("");
    apiClient.get(path, { params: { page, size: PAGE_SIZE } })
      .then(({ data: response }) => {
        if (!Array.isArray(response?.content)) throw new Error("The log response was not in the expected format.");
        if (active) setData(response);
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
  }, [path, page]);

  return { data, loading, error };
}

export default function AdminLogsPage() {
  const [requestPageNumber, setRequestPageNumber] = useState(0);
  const [auditPageNumber, setAuditPageNumber] = useState(0);
  const requestLogs = useLogPage("/api/logs/requests", requestPageNumber);
  const auditLogs = useLogPage("/api/logs/audit", auditPageNumber);

  return (
    <div className="admin-resource-page">
      <header className="admin-resource-header">
        <div>
          <p className="admin-eyebrow">Administration</p>
          <h1>Request &amp; Audit Logs</h1>
          <p>Browse paginated records. The backend does not expose search or filter parameters for these logs.</p>
        </div>
      </header>

      <section className="admin-panel" aria-labelledby="admin-request-logs-title">
        <div className="admin-panel-heading">
          <div>
            <h2 id="admin-request-logs-title">Request Logs</h2>
            <p>{requestLogs.data ? `${requestLogs.data.totalElements} total` : "HTTP request activity"}</p>
          </div>
        </div>
        {requestLogs.error && <div className="admin-alert admin-alert--error" role="alert">{requestLogs.error}</div>}
        {requestLogs.loading ? (
          <p className="admin-state-message" role="status">Loading request logs…</p>
        ) : !requestLogs.error && (requestLogs.data?.content || []).length === 0 ? (
          <p className="admin-state-message">No request logs were found.</p>
        ) : !requestLogs.error ? (
          <div className="admin-table-scroll">
            <table className="admin-data-table">
              <thead>
                <tr>
                  <th scope="col">Time</th>
                  <th scope="col">User</th>
                  <th scope="col">Request</th>
                  <th scope="col">Status</th>
                  <th scope="col">Duration</th>
                  <th scope="col">Client IP</th>
                </tr>
              </thead>
              <tbody>
                {requestLogs.data.content.map((log) => (
                  <tr key={log.logId}>
                    <td>{formatDate(log.createdAt)}</td>
                    <td>{log.username || "—"}</td>
                    <td><span className="admin-method-badge">{log.httpMethod}</span> <span className="admin-break-value">{log.path}</span></td>
                    <td><span className={`admin-status-badge ${log.statusCode >= 500 ? "admin-status--error" : log.statusCode >= 400 ? "admin-status--warning" : "admin-status--active"}`}>{log.statusCode}</span></td>
                    <td>{log.durationMs} ms</td>
                    <td>{log.clientIp || "—"}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : null}
        {!requestLogs.loading && !requestLogs.error && (
          <Pagination label="Request logs" data={requestLogs.data} page={requestPageNumber} setPage={setRequestPageNumber} />
        )}
      </section>

      <section className="admin-panel" aria-labelledby="admin-audit-logs-title">
        <div className="admin-panel-heading">
          <div>
            <h2 id="admin-audit-logs-title">Audit Logs</h2>
            <p>{auditLogs.data ? `${auditLogs.data.totalElements} total` : "Administrative changes"}</p>
          </div>
        </div>
        {auditLogs.error && <div className="admin-alert admin-alert--error" role="alert">{auditLogs.error}</div>}
        {auditLogs.loading ? (
          <p className="admin-state-message" role="status">Loading audit logs…</p>
        ) : !auditLogs.error && (auditLogs.data?.content || []).length === 0 ? (
          <p className="admin-state-message">No audit logs were found.</p>
        ) : !auditLogs.error ? (
          <div className="admin-table-scroll">
            <table className="admin-data-table">
              <thead>
                <tr>
                  <th scope="col">Time</th>
                  <th scope="col">Actor</th>
                  <th scope="col">Action</th>
                  <th scope="col">Entity type</th>
                  <th scope="col">Entity ID</th>
                </tr>
              </thead>
              <tbody>
                {auditLogs.data.content.map((log) => (
                  <tr key={log.auditLogId}>
                    <td>{formatDate(log.createdAt)}</td>
                    <td>{log.actorEmail || "—"}</td>
                    <td><span className="admin-method-badge">{log.action}</span></td>
                    <td>{log.entityType}</td>
                    <td>{log.entityId}</td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : null}
        {!auditLogs.loading && !auditLogs.error && (
          <Pagination label="Audit logs" data={auditLogs.data} page={auditPageNumber} setPage={setAuditPageNumber} />
        )}
      </section>
    </div>
  );
}
