import { useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import apiClient from "../api/apiClient";

const NEXT_LIFECYCLE = {
  DRAFT: "PUBLISHED",
  PUBLISHED: "DEPRECATED",
  DEPRECATED: "RETIRED",
};

function formatDate(value) {
  if (!value) return "—";
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? "—" : date.toLocaleString();
}

function getErrorMessage(error) {
  return error.response?.data?.message || error.message || "Unable to load API details.";
}

function isValidId(value) {
  return /^\d+$/.test(value || "") && Number.isSafeInteger(Number(value)) && Number(value) > 0;
}

export default function AdminApiDetailsPage() {
  const { apiId } = useParams();
  const [api, setApi] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");
  const [actionError, setActionError] = useState("");
  const [actionLoading, setActionLoading] = useState(false);

  useEffect(() => {
    let active = true;
    if (!isValidId(apiId)) {
      setLoading(false);
      setError("Enter a valid API ID.");
      return undefined;
    }

    setLoading(true);
    setError("");
    apiClient.get(`/api/apis/${apiId}`)
      .then(({ data }) => {
        if (active) setApi(data);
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
  }, [apiId]);

  async function advanceLifecycle() {
    const nextStatus = NEXT_LIFECYCLE[api?.lifecycleStatus];
    if (!nextStatus || !window.confirm(`Change this API lifecycle status to ${nextStatus}?`)) return;
    setActionLoading(true);
    setActionError("");
    try {
      const { data } = await apiClient.patch(`/api/apis/${apiId}/lifecycle`, { status: nextStatus });
      setApi(data);
    } catch (requestError) {
      setActionError(getErrorMessage(requestError));
    } finally {
      setActionLoading(false);
    }
  }

  return (
    <div className="admin-resource-page">
      <header className="admin-resource-header">
        <div>
          <p className="admin-eyebrow">API Catalog</p>
          <h1>API Details</h1>
          <p>Review the saved API fields and supported lifecycle transition.</p>
        </div>
        <Link className="admin-secondary-button" to="/admin/apis">Back to Catalog</Link>
      </header>

      {loading ? (
        <section className="admin-panel"><p className="admin-state-message" role="status">Loading API details…</p></section>
      ) : error ? (
        <section className="admin-panel"><div className="admin-alert admin-alert--error" role="alert">{error}</div></section>
      ) : api ? (
        <section className="admin-panel admin-detail-panel" aria-labelledby="admin-api-detail-title">
          <div className="admin-panel-heading">
            <div>
              <h2 id="admin-api-detail-title">{api.name}</h2>
              <p>API ID {api.apiId}</p>
            </div>
            <div className="admin-row-actions">
              <Link className="admin-secondary-button" to={`/admin/apis/${api.apiId}/edit`}>Edit API</Link>
              {NEXT_LIFECYCLE[api.lifecycleStatus] && (
                <button
                  className="admin-primary-button"
                  type="button"
                  disabled={actionLoading}
                  onClick={advanceLifecycle}
                >
                  {actionLoading ? "Updating…" : `Advance to ${NEXT_LIFECYCLE[api.lifecycleStatus]}`}
                </button>
              )}
            </div>
          </div>
          {actionError && <div className="admin-alert admin-alert--error" role="alert">{actionError}</div>}
          <dl className="admin-detail-grid">
            <div><dt>Description</dt><dd>{api.description || "—"}</dd></div>
            <div><dt>Base URL</dt><dd className="admin-break-value">{api.baseUrl || "—"}</dd></div>
            <div><dt>Endpoint</dt><dd className="admin-break-value">{api.endpoint || "—"}</dd></div>
            <div><dt>HTTP method</dt><dd>{api.httpMethod || "—"}</dd></div>
            <div><dt>API status</dt><dd>{api.status || "—"}</dd></div>
            <div><dt>Lifecycle status</dt><dd>{api.lifecycleStatus || "—"}</dd></div>
            <div><dt>Created</dt><dd>{formatDate(api.createdAt)}</dd></div>
            <div><dt>Updated</dt><dd>{formatDate(api.updatedAt)}</dd></div>
          </dl>
        </section>
      ) : null}
    </div>
  );
}
