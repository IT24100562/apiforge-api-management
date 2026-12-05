import { useEffect, useState } from "react";
import apiClient from "../api/apiClient.js";

const DAY_MS = 24 * 60 * 60 * 1000;
const MAX_RANGE_MS = 90 * DAY_MS;

function toLocalDateTimeInput(date) {
  const localDate = new Date(date.getTime() - date.getTimezoneOffset() * 60_000);
  return localDate.toISOString().slice(0, 16);
}

function createInitialRange() {
  const to = new Date();
  const from = new Date(to.getTime() - 7 * DAY_MS);
  return {
    draft: {
      from: toLocalDateTimeInput(from),
      to: toLocalDateTimeInput(to),
    },
    applied: {
      from: from.toISOString(),
      to: to.toISOString(),
    },
  };
}

function isUsageSummary(data) {
  return Boolean(
    data
    && Number.isFinite(data.requestCount)
    && Number.isFinite(data.successfulRequests)
    && Number.isFinite(data.clientErrorRequests)
    && Number.isFinite(data.serverErrorRequests)
    && Number.isFinite(data.averageDurationMs),
  );
}

function formatNumber(value) {
  return Number.isFinite(value) ? new Intl.NumberFormat().format(value) : "—";
}

function formatDuration(value) {
  return Number.isFinite(value)
    ? new Intl.NumberFormat(undefined, { maximumFractionDigits: 2 }).format(value)
    : "—";
}

function getErrorMessage(error, fallback) {
  const message = error?.response?.data?.message;
  return typeof message === "string" && message.trim() ? message : fallback;
}

function MetricCard({ label, value, tone }) {
  return (
    <article className="dashboard-metric">
      <div className="metric-heading">
        <span>{label}</span>
      </div>
      <strong className="metric-value">{value}</strong>
      <span className="metric-detail">{tone}</span>
    </article>
  );
}

export default function DeveloperUsagePage() {
  const [apiKeys, setApiKeys] = useState(null);
  const [keysLoading, setKeysLoading] = useState(true);
  const [keysError, setKeysError] = useState("");
  const [selectedApiKeyId, setSelectedApiKeyId] = useState("");
  const [range, setRange] = useState(createInitialRange);
  const [rangeError, setRangeError] = useState("");
  const [summary, setSummary] = useState(null);
  const [summaryLoading, setSummaryLoading] = useState(false);
  const [summaryError, setSummaryError] = useState("");

  useEffect(() => {
    let active = true;

    async function loadApiKeys() {
      setKeysLoading(true);
      setKeysError("");
      try {
        const response = await apiClient.get("/api/api-keys");
        if (!Array.isArray(response.data)) {
          throw new Error("The API key response was invalid.");
        }
        const keys = response.data.map((key) => ({
          apiKeyId: key.apiKeyId,
          name: key.name,
          keyId: key.keyId,
          revokedAt: key.revokedAt,
        }));
        if (active) {
          setApiKeys(keys);
          setSelectedApiKeyId((current) =>
            current || (keys[0]?.apiKeyId == null ? "" : String(keys[0].apiKeyId)),
          );
        }
      } catch {
        if (active) {
          setApiKeys(null);
          setKeysError("Unable to load your API keys.");
        }
      } finally {
        if (active) {
          setKeysLoading(false);
        }
      }
    }

    loadApiKeys();
    return () => {
      active = false;
    };
  }, []);

  useEffect(() => {
    let active = true;

    if (!selectedApiKeyId) {
      setSummary(null);
      setSummaryError("");
      setSummaryLoading(false);
      return () => {
        active = false;
      };
    }

    async function loadSummary() {
      setSummaryLoading(true);
      setSummaryError("");
      try {
        const response = await apiClient.get(
          `/api/api-keys/${encodeURIComponent(selectedApiKeyId)}/usage/summary`,
          { params: range.applied },
        );
        if (!isUsageSummary(response.data)) {
          throw new Error("The usage summary response was invalid.");
        }
        if (active) {
          setSummary(response.data);
        }
      } catch (error) {
        if (active) {
          setSummary(null);
          setSummaryError(getErrorMessage(error, "Unable to load usage analytics."));
        }
      } finally {
        if (active) {
          setSummaryLoading(false);
        }
      }
    }

    loadSummary();
    return () => {
      active = false;
    };
  }, [range.applied, selectedApiKeyId]);

  function applyDateRange(event) {
    event.preventDefault();
    setRangeError("");

    const from = new Date(range.draft.from);
    const to = new Date(range.draft.to);
    const duration = to.getTime() - from.getTime();

    if (
      Number.isNaN(from.getTime())
      || Number.isNaN(to.getTime())
      || duration <= 0
    ) {
      setRangeError("Choose a valid range where the start is before the end.");
      return;
    }
    if (to.getTime() > Date.now()) {
      setRangeError("The end of the range cannot be in the future.");
      return;
    }
    if (duration > MAX_RANGE_MS) {
      setRangeError("Usage analytics supports ranges up to 90 days.");
      return;
    }

    setRange((current) => ({
      ...current,
      applied: { from: from.toISOString(), to: to.toISOString() },
    }));
  }

  const hasKeys = Array.isArray(apiKeys) && apiKeys.length > 0;

  return (
    <div className="developer-resource-page">
      <header className="developer-resource-heading">
        <div>
          <p className="eyebrow">DEVELOPER PORTAL</p>
          <h1>Usage Analytics</h1>
          <p className="muted">Usage statistics recorded for your API keys.</p>
        </div>
      </header>

      <section className="dashboard-card usage-filter-card" aria-label="Usage filters">
        <div className="usage-filter-row">
          <div className="usage-key-select">
            <label htmlFor="usage-api-key">API key</label>
            {keysLoading ? (
              <p className="dashboard-loading" role="status">Loading API keys...</p>
            ) : keysError ? (
              <p className="dashboard-inline-error" role="alert">{keysError}</p>
            ) : !hasKeys ? (
              <p className="empty-hint">Create an API key to view usage.</p>
            ) : (
              <select
                id="usage-api-key"
                onChange={(event) => setSelectedApiKeyId(event.target.value)}
                value={selectedApiKeyId}
              >
                {apiKeys.map((key) => (
                  <option key={key.apiKeyId} value={String(key.apiKeyId)}>
                    {key.name || key.keyId || `API key ${key.apiKeyId}`}
                    {key.revokedAt ? " (revoked)" : ""}
                  </option>
                ))}
              </select>
            )}
          </div>

          <form className="usage-range-form" onSubmit={applyDateRange}>
            <div>
              <label htmlFor="usage-from">From</label>
              <input
                id="usage-from"
                onChange={(event) =>
                  setRange((current) => ({
                    ...current,
                    draft: { ...current.draft, from: event.target.value },
                  }))
                }
                required
                type="datetime-local"
                value={range.draft.from}
              />
            </div>
            <div>
              <label htmlFor="usage-to">To</label>
              <input
                id="usage-to"
                onChange={(event) =>
                  setRange((current) => ({
                    ...current,
                    draft: { ...current.draft, to: event.target.value },
                  }))
                }
                required
                type="datetime-local"
                value={range.draft.to}
              />
            </div>
            <button className="primary-button usage-range-submit" type="submit">
              Apply range
            </button>
          </form>
        </div>
        {rangeError && <p className="dashboard-inline-error" role="alert">{rangeError}</p>}
      </section>

      {keysLoading ? null : keysError ? null : !hasKeys ? (
        null
      ) : summaryLoading ? (
        <p className="dashboard-loading" role="status">Loading usage analytics...</p>
      ) : summaryError ? (
        <p className="dashboard-alert" role="alert">{summaryError}</p>
      ) : summary ? (
        <>
          {summary.requestCount === 0 && (
            <p className="catalog-empty-state usage-empty-state">
              No requests were recorded for this API key in the selected range.
            </p>
          )}
          <section className="dashboard-metrics usage-metrics" aria-label="Usage statistics">
            <MetricCard
              label="Requests"
              value={formatNumber(summary.requestCount)}
              tone="Total recorded requests"
            />
            <MetricCard
              label="Successful requests"
              value={formatNumber(summary.successfulRequests)}
              tone="HTTP status below 400"
            />
            <MetricCard
              label="Client errors"
              value={formatNumber(summary.clientErrorRequests)}
              tone="HTTP 4xx responses"
            />
            <MetricCard
              label="Server errors"
              value={formatNumber(summary.serverErrorRequests)}
              tone="HTTP 5xx responses"
            />
            <MetricCard
              label="Average duration"
              value={`${formatDuration(summary.averageDurationMs)} ms`}
              tone="Recorded request duration"
            />
          </section>
        </>
      ) : null}
    </div>
  );
}
