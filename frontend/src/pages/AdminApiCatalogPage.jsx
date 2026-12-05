import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import apiClient from "../api/apiClient";

const PAGE_SIZE = 20;
const HTTP_METHODS = ["GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS", "HEAD"];

function formatDate(value) {
  if (!value) return "—";
  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? "—" : date.toLocaleString();
}

function getErrorMessage(error) {
  return error.response?.data?.message || error.message || "Unable to load APIs.";
}

function StatusBadge({ value }) {
  const normalized = String(value || "unknown").toLowerCase();
  return (
    <span className={`admin-status-badge admin-status--${normalized}`}>
      {value || "Unknown"}
    </span>
  );
}

export default function AdminApiCatalogPage() {
  const [page, setPage] = useState(0);
  const [searchInput, setSearchInput] = useState("");
  const [filters, setFilters] = useState({ search: "", httpMethod: "", status: "" });
  const [apiPage, setApiPage] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    let active = true;
    setLoading(true);
    setError("");

    apiClient.get("/api/apis", {
      params: {
        page,
        size: PAGE_SIZE,
        ...(filters.search ? { search: filters.search } : {}),
        ...(filters.httpMethod ? { httpMethod: filters.httpMethod } : {}),
        ...(filters.status ? { status: filters.status } : {}),
      },
    }).then(({ data }) => {
      if (!Array.isArray(data?.content)) {
        throw new Error("The API catalog response was not in the expected format.");
      }
      if (active) setApiPage(data);
    }).catch((requestError) => {
      if (active) setError(getErrorMessage(requestError));
    }).finally(() => {
      if (active) setLoading(false);
    });

    return () => {
      active = false;
    };
  }, [page, filters]);

  function applyFilters(event) {
    event.preventDefault();
    setPage(0);
    setFilters((current) => ({ ...current, search: searchInput.trim() }));
  }

  function updateFilter(name, value) {
    setPage(0);
    setFilters((current) => ({ ...current, [name]: value }));
  }

  const rows = apiPage?.content || [];

  return (
    <div className="admin-resource-page">
      <header className="admin-resource-header">
        <div>
          <p className="admin-eyebrow">Administration</p>
          <h1>API Catalog Management</h1>
          <p>Search APIs, review their details, and manage their lifecycle.</p>
        </div>
        <Link className="admin-primary-button" to="/admin/apis/new">Create API</Link>
      </header>

      <section className="admin-panel" aria-labelledby="admin-api-catalog-title">
        <div className="admin-panel-heading">
          <div>
            <h2 id="admin-api-catalog-title">APIs</h2>
            <p>{apiPage ? `${apiPage.totalElements} total` : "Catalog records"}</p>
          </div>
        </div>

        <form className="admin-filter-form" onSubmit={applyFilters}>
          <label className="admin-filter-search">
            <span>Search APIs</span>
            <input
              type="search"
              value={searchInput}
              onChange={(event) => setSearchInput(event.target.value)}
              placeholder="Name or description"
              aria-label="Search API name or description"
            />
          </label>
          <label>
            <span>HTTP method</span>
            <select
              value={filters.httpMethod}
              onChange={(event) => updateFilter("httpMethod", event.target.value)}
            >
              <option value="">All methods</option>
              {HTTP_METHODS.map((method) => <option key={method} value={method}>{method}</option>)}
            </select>
          </label>
          <label>
            <span>API status</span>
            <select
              value={filters.status}
              onChange={(event) => updateFilter("status", event.target.value)}
            >
              <option value="">All statuses</option>
              <option value="ACTIVE">ACTIVE</option>
            </select>
          </label>
          <button className="admin-secondary-button" type="submit">Search</button>
        </form>

        {error && <div className="admin-alert admin-alert--error" role="alert">{error}</div>}
        {loading ? (
          <p className="admin-state-message" role="status">Loading APIs…</p>
        ) : !error && rows.length === 0 ? (
          <p className="admin-state-message">No APIs match the selected filters.</p>
        ) : !error ? (
          <div className="admin-table-scroll">
            <table className="admin-data-table">
              <thead>
                <tr>
                  <th scope="col">API</th>
                  <th scope="col">Method</th>
                  <th scope="col">API status</th>
                  <th scope="col">Lifecycle</th>
                  <th scope="col">Created</th>
                  <th scope="col">Actions</th>
                </tr>
              </thead>
              <tbody>
                {rows.map((api) => (
                  <tr key={api.apiId}>
                    <td>
                      <strong>{api.name}</strong>
                      <span className="admin-table-secondary">{api.endpoint}</span>
                    </td>
                    <td><span className="admin-method-badge">{api.httpMethod}</span></td>
                    <td><StatusBadge value={api.status} /></td>
                    <td><StatusBadge value={api.lifecycleStatus} /></td>
                    <td>{formatDate(api.createdAt)}</td>
                    <td>
                      <div className="admin-row-actions">
                        <Link className="admin-text-link" to={`/admin/apis/${api.apiId}`}>Details</Link>
                        <Link className="admin-text-link" to={`/admin/apis/${api.apiId}/edit`}>Edit</Link>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : null}

        {!loading && !error && apiPage && apiPage.totalPages > 1 && (
          <nav className="admin-pagination" aria-label="API catalog pagination">
            <button
              className="admin-secondary-button"
              type="button"
              disabled={apiPage.first}
              onClick={() => setPage((current) => Math.max(0, current - 1))}
            >
              Previous
            </button>
            <span>Page {apiPage.number + 1} of {apiPage.totalPages}</span>
            <button
              className="admin-secondary-button"
              type="button"
              disabled={apiPage.last}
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
