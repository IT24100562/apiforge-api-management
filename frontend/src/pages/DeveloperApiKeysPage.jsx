import { useEffect, useState } from "react";
import apiClient from "../api/apiClient.js";

const MAX_KEY_VALIDITY_MS = 90 * 24 * 60 * 60 * 1000;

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

function safeKeyFields(key) {
  return {
    apiKeyId: key.apiKeyId,
    keyId: key.keyId,
    name: key.name,
    createdAt: key.createdAt,
    expiresAt: key.expiresAt,
    revokedAt: key.revokedAt,
  };
}

export default function DeveloperApiKeysPage() {
  const [apiKeys, setApiKeys] = useState(null);
  const [listLoading, setListLoading] = useState(true);
  const [listError, setListError] = useState("");
  const [refreshVersion, setRefreshVersion] = useState(0);
  const [name, setName] = useState("");
  const [expiresAt, setExpiresAt] = useState("");
  const [creating, setCreating] = useState(false);
  const [createError, setCreateError] = useState("");
  const [createdSecret, setCreatedSecret] = useState(null);
  const [revokingId, setRevokingId] = useState(null);
  const [actionError, setActionError] = useState("");

  useEffect(() => {
    let active = true;

    async function loadApiKeys() {
      setListLoading(true);
      setListError("");

      try {
        const response = await apiClient.get("/api/api-keys");
        if (!Array.isArray(response.data)) {
          throw new Error("The API key response was invalid.");
        }
        if (active) {
          setApiKeys(response.data.map(safeKeyFields));
        }
      } catch {
        if (active) {
          setApiKeys(null);
          setListError("Unable to load your API keys. Please try again later.");
        }
      } finally {
        if (active) {
          setListLoading(false);
        }
      }
    }

    loadApiKeys();
    return () => {
      active = false;
    };
  }, [refreshVersion]);

  async function handleCreate(event) {
    event.preventDefault();
    setCreateError("");
    setActionError("");
    setCreatedSecret(null);

    const trimmedName = name.trim();
    const expiry = new Date(expiresAt);
    const now = Date.now();

    if (!trimmedName || trimmedName.length > 100) {
      setCreateError("Enter a key name between 1 and 100 characters.");
      return;
    }
    if (!expiresAt || Number.isNaN(expiry.getTime()) || expiry.getTime() <= now) {
      setCreateError("Choose an expiry date and time in the future.");
      return;
    }
    if (expiry.getTime() - now > MAX_KEY_VALIDITY_MS) {
      setCreateError("API keys cannot be valid for more than 90 days.");
      return;
    }

    setCreating(true);
    try {
      const response = await apiClient.post("/api/api-keys", {
        name: trimmedName,
        expiresAt: expiry.toISOString(),
      });
      const secret = response.data?.apiKey;

      setName("");
      setExpiresAt("");
      setRefreshVersion((version) => version + 1);

      if (typeof secret === "string" && secret.length > 0) {
        setCreatedSecret(secret);
      } else {
        setCreateError(
          "The key was created, but its one-time secret was not returned. It cannot be retrieved again.",
        );
      }
    } catch (error) {
      setCreateError(getErrorMessage(error, "Unable to create the API key."));
    } finally {
      setCreating(false);
    }
  }

  async function handleRevoke(apiKey) {
    if (!window.confirm(`Revoke API key "${apiKey.name}"? This cannot be undone.`)) {
      return;
    }

    setActionError("");
    setRevokingId(apiKey.apiKeyId);
    try {
      await apiClient.delete(`/api/api-keys/${apiKey.apiKeyId}`);
      setRefreshVersion((version) => version + 1);
    } catch (error) {
      setActionError(getErrorMessage(error, "Unable to revoke this API key."));
    } finally {
      setRevokingId(null);
    }
  }

  return (
    <div className="developer-resource-page">
      <header className="developer-resource-heading">
        <div>
          <p className="eyebrow">DEVELOPER PORTAL</p>
          <h1>API Key Management</h1>
          <p className="muted">Create, review, and revoke your API keys.</p>
        </div>
      </header>

      <section className="dashboard-card developer-form-card" aria-labelledby="create-key-heading">
        <div className="dashboard-card-heading">
          <div>
            <h2 id="create-key-heading">Create an API key</h2>
            <p>Keys expire within 90 days and are shown only once.</p>
          </div>
        </div>

        <form className="developer-form-grid" onSubmit={handleCreate}>
          <div>
            <label htmlFor="api-key-name">Key name</label>
            <input
              id="api-key-name"
              maxLength={100}
              onChange={(event) => setName(event.target.value)}
              required
              value={name}
            />
          </div>
          <div>
            <label htmlFor="api-key-expiry">Expires at</label>
            <input
              id="api-key-expiry"
              onChange={(event) => setExpiresAt(event.target.value)}
              required
              type="datetime-local"
              value={expiresAt}
            />
          </div>
          <button className="primary-button developer-form-submit" disabled={creating} type="submit">
            {creating ? "Creating..." : "Create key"}
          </button>
        </form>

        {createError && <p className="dashboard-inline-error" role="alert">{createError}</p>}

        {createdSecret && (
          <section
            className="one-time-secret"
            aria-labelledby="one-time-secret-heading"
            aria-live="polite"
          >
            <div>
              <h3 id="one-time-secret-heading">Your API key secret</h3>
              <p>Copy and store this secret securely now. It will not be shown again.</p>
              <code>{createdSecret}</code>
            </div>
            <button
              className="catalog-reset-button"
              onClick={() => setCreatedSecret(null)}
              type="button"
            >
              Dismiss
            </button>
          </section>
        )}
      </section>

      <section className="dashboard-card developer-list-card" aria-labelledby="api-keys-heading">
        <div className="dashboard-card-heading">
          <div>
            <h2 id="api-keys-heading">Your API keys</h2>
            <p>Secrets are not included in this list.</p>
          </div>
        </div>

        {actionError && <p className="dashboard-inline-error" role="alert">{actionError}</p>}
        {listLoading ? (
          <p className="dashboard-loading" role="status">Loading API keys...</p>
        ) : listError ? (
          <p className="dashboard-inline-error" role="alert">{listError}</p>
        ) : apiKeys.length === 0 ? (
          <p className="empty-hint">You have not created any API keys.</p>
        ) : (
          <div className="developer-table-wrap">
            <table className="requests-table developer-data-table developer-key-management-table">
              <caption className="visually-hidden">Your API keys</caption>
              <thead>
                <tr>
                  <th scope="col">Name</th>
                  <th scope="col">Key ID</th>
                  <th scope="col">Created</th>
                  <th scope="col">Expires</th>
                  <th scope="col">Status</th>
                  <th scope="col">Action</th>
                </tr>
              </thead>
              <tbody>
                {apiKeys.map((apiKey) => {
                  const revoked = Boolean(apiKey.revokedAt);
                  return (
                    <tr key={apiKey.apiKeyId}>
                      <td>{apiKey.name || "—"}</td>
                      <td><code>{apiKey.keyId || "—"}</code></td>
                      <td>{formatDate(apiKey.createdAt)}</td>
                      <td>{formatDate(apiKey.expiresAt)}</td>
                      <td>
                        <span className={`key-status-badge ${revoked ? "is-revoked" : "is-not-revoked"}`}>
                          {revoked ? `Revoked ${formatDate(apiKey.revokedAt)}` : "Not revoked"}
                        </span>
                      </td>
                      <td>
                        {!revoked && (
                          <button
                            className="key-revoke-button"
                            disabled={revokingId !== null}
                            onClick={() => handleRevoke(apiKey)}
                            type="button"
                          >
                            {revokingId === apiKey.apiKeyId ? "Revoking..." : "Revoke"}
                          </button>
                        )}
                      </td>
                    </tr>
                  );
                })}
              </tbody>
            </table>
          </div>
        )}
      </section>
    </div>
  );
}
