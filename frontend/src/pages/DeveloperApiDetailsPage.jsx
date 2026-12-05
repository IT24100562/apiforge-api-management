import { useEffect, useState } from "react";
import { Link, useParams } from "react-router-dom";
import apiClient from "../api/apiClient.js";

const MAX_API_ID = "9223372036854775807";

function isValidApiId(apiId) {
  return typeof apiId === "string"
    && /^[1-9]\d{0,18}$/.test(apiId)
    && (apiId.length < MAX_API_ID.length || apiId <= MAX_API_ID);
}

function isApiDetails(data) {
  return Boolean(
    data
    && typeof data === "object"
    && !Array.isArray(data)
    && data.apiId !== null
    && data.apiId !== undefined,
  );
}

function formatDate(value) {
  if (!value) {
    return "—";
  }

  const date = new Date(value);
  return Number.isNaN(date.getTime()) ? "—" : date.toLocaleString();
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

function DetailValue({ children }) {
  return <dd>{children || "—"}</dd>;
}

export default function DeveloperApiDetailsPage() {
  const { apiId } = useParams();
  const [result, setResult] = useState({ status: "loading", api: null });

  useEffect(() => {
    let active = true;

    if (!isValidApiId(apiId)) {
      setResult({ status: "not-found", api: null, invalidId: true });
      return () => {
        active = false;
      };
    }

    setResult({ status: "loading", api: null });

    async function loadApi() {
      try {
        const response = await apiClient.get(`/api/apis/${encodeURIComponent(apiId)}`);
        if (!isApiDetails(response.data)) {
          throw new Error("The API details response was invalid.");
        }
        if (active) {
          setResult({ status: "loaded", api: response.data });
        }
      } catch (error) {
        if (!active) {
          return;
        }

        setResult({
          status: error.response?.status === 404 ? "not-found" : "error",
          api: null,
          invalidId: false,
        });
      }
    }

    loadApi();
    return () => {
      active = false;
    };
  }, [apiId]);

  const api = result.api;

  return (
    <div className="developer-api-details">
      <header className="api-details-page-heading">
        <div>
          <p className="eyebrow">DEVELOPER PORTAL</p>
          <h1>API Details</h1>
        </div>
        <Link className="catalog-back-link" to="/developer/apis">
          Back to Catalog
        </Link>
      </header>

      {result.status === "loading" && (
        <p className="dashboard-loading" role="status" aria-live="polite">
          Loading API details...
        </p>
      )}

      {result.status === "error" && (
        <p className="dashboard-alert" role="alert">
          Unable to load API details. Please try again later.
        </p>
      )}

      {result.status === "not-found" && (
        <section className="api-details-message" aria-labelledby="api-not-found-heading">
          <h2 id="api-not-found-heading">
            {result.invalidId ? "Invalid API ID" : "API not found"}
          </h2>
          <p>
            {result.invalidId
              ? "The API ID in this address is invalid."
              : "The requested API could not be found."}
          </p>
        </section>
      )}

      {result.status === "loaded" && api && (
        <article className="dashboard-card api-details-card">
          <header className="api-details-card-heading">
            <div>
              <p className="eyebrow">API</p>
              <h2>{api.name || "—"}</h2>
            </div>
          </header>

          <section className="api-details-description" aria-labelledby="api-description-heading">
            <h3 id="api-description-heading">Description</h3>
            <p>{api.description || "—"}</p>
          </section>

          <dl className="api-details-grid">
            <div>
              <dt>API ID</dt>
              <DetailValue>{api.apiId}</DetailValue>
            </div>
            <div>
              <dt>HTTP method</dt>
              <DetailValue>{api.httpMethod}</DetailValue>
            </div>
            <div>
              <dt>API status</dt>
              <DetailValue>{api.status}</DetailValue>
            </div>
            <div>
              <dt>Lifecycle status</dt>
              <dd>
                <span className={`catalog-lifecycle-badge ${getLifecycleTone(api.lifecycleStatus)}`}>
                  {api.lifecycleStatus || "—"}
                </span>
              </dd>
            </div>
            <div className="api-details-grid-wide">
              <dt>Base URL</dt>
              <DetailValue><code>{api.baseUrl}</code></DetailValue>
            </div>
            <div className="api-details-grid-wide">
              <dt>Endpoint</dt>
              <DetailValue><code>{api.endpoint}</code></DetailValue>
            </div>
            <div>
              <dt>Created date</dt>
              <DetailValue>{formatDate(api.createdAt)}</DetailValue>
            </div>
            <div>
              <dt>Updated date</dt>
              <DetailValue>{formatDate(api.updatedAt)}</DetailValue>
            </div>
          </dl>
        </article>
      )}
    </div>
  );
}
