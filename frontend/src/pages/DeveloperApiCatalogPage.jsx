import { Link } from "react-router-dom";
import { useEffect, useState } from "react";
import apiClient from "../api/apiClient.js";

const PAGE_SIZE = 20;
const HTTP_METHODS = ["GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS", "HEAD"];
const EMPTY_FILTERS = { search: "", httpMethod: "", status: "" };

function isApiPage(data) {
  return Boolean(
    data
    && Array.isArray(data.content)
    && Number.isFinite(data.totalElements)
    && Number.isInteger(data.totalPages)
    && Number.isInteger(data.size)
    && Number.isInteger(data.number)
    && typeof data.first === "boolean"
    && typeof data.last === "boolean"
    && typeof data.empty === "boolean",
  );
}

function getLifecycleTone(status) {
  switch (status) {
    case "PUBLISHED":
      return "is-published";
    case "DRAFT":
      return "is-draft";
    case "DEPRECATED":
      return "is-deprecated";
    case "RETIRED":
      return "is-retired";
    default:
      return "is-unknown";
  }
}

function ApiCard({ api }) {
  return (
    <li>
      <article className="catalog-api-card">
        <header className="catalog-api-card-heading">
          <span className="catalog-method-badge">{api.httpMethod || "—"}</span>
          <span className={`catalog-lifecycle-badge ${getLifecycleTone(api.lifecycleStatus)}`}>
            {api.lifecycleStatus || "—"}
          </span>
        </header>

        <h2>{api.name || "—"}</h2>
        <p className="catalog-api-description">{api.description || "—"}</p>

        <dl className="catalog-api-endpoints">
          <div>
            <dt>Endpoint</dt>
            <dd><code>{api.endpoint || "—"}</code></dd>
          </div>
          {api.baseUrl && (
            <div>
              <dt>Base URL</dt>
              <dd><code>{api.baseUrl}</code></dd>
            </div>
          )}
        </dl>
        <Link className="catalog-details-link" to={`/developer/apis/${api.apiId}`}>
          View details
        </Link>
      </article>
    </li>
  );
}

export default function DeveloperApiCatalogPage() {
  const [formFilters, setFormFilters] = useState(EMPTY_FILTERS);
  const [filters, setFilters] = useState(EMPTY_FILTERS);
  const [page, setPage] = useState(0);
  const [apiPage, setApiPage] = useState(null);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState("");

  useEffect(() => {
    let active = true;

    async function loadApis() {
      setLoading(true);
      setError("");

      const params = { page, size: PAGE_SIZE };
      if (filters.search) {
        params.search = filters.search;
      }
      if (filters.httpMethod) {
        params.httpMethod = filters.httpMethod;
      }
      if (filters.status) {
        params.status = filters.status;
      }

      try {
        const response = await apiClient.get("/api/apis", { params });
        if (!isApiPage(response.data)) {
          throw new Error("The API catalog response was invalid.");
        }
        if (active) {
          setApiPage(response.data);
        }
      } catch {
        if (active) {
          setApiPage(null);
          setError("Unable to load the API catalog. Please try again later.");
        }
      } finally {
        if (active) {
          setLoading(false);
        }
      }
    }

    loadApis();
    return () => {
      active = false;
    };
  }, [filters, page]);

  function handleFilterSubmit(event) {
    event.preventDefault();
    setPage(0);
    setFilters({
      search: formFilters.search.trim(),
      httpMethod: formFilters.httpMethod,
      status: formFilters.status,
    });
  }

  function handleFilterReset() {
    setFormFilters(EMPTY_FILTERS);
    setFilters(EMPTY_FILTERS);
    setPage(0);
  }

  const hasAppliedFilters = Object.values(filters).some(Boolean);
  const apis = apiPage?.content ?? [];

  return (
    <div className="developer-catalog">
      <header className="catalog-page-heading">
        <div>
          <p className="eyebrow">DEVELOPER PORTAL</p>
          <h1>API Catalog</h1>
          <p className="muted">Browse APIs available in the APIForge catalog.</p>
        </div>
        {!loading && !error && apiPage && (
          <p className="catalog-result-count">
            {new Intl.NumberFormat().format(apiPage.totalElements)} APIs
          </p>
        )}
      </header>

      <section className="dashboard-card catalog-filter-card" aria-label="Filter APIs">
        <form className="catalog-filter-form" onSubmit={handleFilterSubmit}>
          <div className="catalog-search-field">
            <label htmlFor="catalog-search">Search APIs</label>
            <input
              id="catalog-search"
              onChange={(event) =>
                setFormFilters((current) => ({ ...current, search: event.target.value }))
              }
              placeholder="Search by name or description"
              type="search"
              value={formFilters.search}
            />
          </div>

          <div>
            <label htmlFor="catalog-method">HTTP method</label>
            <select
              id="catalog-method"
              onChange={(event) =>
                setFormFilters((current) => ({ ...current, httpMethod: event.target.value }))
              }
              value={formFilters.httpMethod}
            >
              <option value="">All methods</option>
              {HTTP_METHODS.map((method) => (
                <option key={method} value={method}>{method}</option>
              ))}
            </select>
          </div>

          <div>
            <label htmlFor="catalog-status">API status</label>
            <select
              id="catalog-status"
              onChange={(event) =>
                setFormFilters((current) => ({ ...current, status: event.target.value }))
              }
              value={formFilters.status}
            >
              <option value="">All statuses</option>
              <option value="ACTIVE">Active</option>
            </select>
          </div>

          <div className="catalog-filter-actions">
            <button className="primary-button" type="submit">Search</button>
            <button
              className="catalog-reset-button"
              onClick={handleFilterReset}
              type="button"
            >
              Clear
            </button>
          </div>
        </form>
      </section>

      <section
        className="catalog-results"
        aria-label="API catalog results"
        aria-busy={loading}
      >
        {loading ? (
          <p className="dashboard-loading" role="status">Loading API catalog...</p>
        ) : error ? (
          <p className="dashboard-alert" role="alert">{error}</p>
        ) : apiPage.empty || apis.length === 0 ? (
          <p className="catalog-empty-state">
            {hasAppliedFilters
              ? "No APIs match the selected filters."
              : "No APIs are available in the catalog."}
          </p>
        ) : (
          <ul className="catalog-api-grid">
            {apis.map((api) => (
              <ApiCard key={api.apiId} api={api} />
            ))}
          </ul>
        )}
      </section>

      {!loading && !error && apiPage && apiPage.totalPages > 0 && (
        <nav className="catalog-pagination" aria-label="API catalog pagination">
          <button
            className="catalog-page-button"
            disabled={loading || apiPage.first}
            onClick={() => setPage(Math.max(0, apiPage.number - 1))}
            type="button"
          >
            Previous
          </button>
          <span aria-live="polite">
            Page {apiPage.number + 1} of {apiPage.totalPages}
          </span>
          <button
            className="catalog-page-button"
            disabled={loading || apiPage.last}
            onClick={() => setPage(apiPage.number + 1)}
            type="button"
          >
            Next
          </button>
        </nav>
      )}
    </div>
  );
}
