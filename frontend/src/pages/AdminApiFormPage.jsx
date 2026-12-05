import { useEffect, useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import apiClient from "../api/apiClient";

const HTTP_METHODS = ["GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS", "HEAD"];
const EMPTY_FORM = {
  name: "",
  description: "",
  baseUrl: "",
  endpoint: "",
  httpMethod: "GET",
  status: "ACTIVE",
};

function getErrorMessage(error) {
  return error.response?.data?.message || error.message || "Unable to save the API.";
}

function getFieldErrors(error) {
  const fieldErrors = error.response?.data?.fieldErrors;
  if (!fieldErrors || typeof fieldErrors !== "object") return [];
  return Object.entries(fieldErrors).flatMap(([field, messages]) =>
    (Array.isArray(messages) ? messages : [messages]).map((message) => `${field}: ${message}`));
}

function isValidId(value) {
  return /^\d+$/.test(value || "") && Number.isSafeInteger(Number(value)) && Number(value) > 0;
}

function validateForm(form) {
  const errors = [];
  if (!form.name.trim() || form.name.length > 100) errors.push("Name is required and must be 100 characters or fewer.");
  if (form.description.length > 500) errors.push("Description must be 500 characters or fewer.");
  if (!form.endpoint.trim() || form.endpoint.length > 100) errors.push("Endpoint is required and must be 100 characters or fewer.");
  if (!HTTP_METHODS.includes(form.httpMethod)) errors.push("Select a supported HTTP method.");
  if (!form.status.trim() || !/^[A-Z][A-Z0-9_-]{0,19}$/i.test(form.status)) {
    errors.push("API status must start with a letter and contain only letters, numbers, underscores, or hyphens (up to 20 characters).");
  }
  if (!form.baseUrl.trim() || form.baseUrl.length > 255) {
    errors.push("Base URL is required and must be 255 characters or fewer.");
  } else {
    try {
      const url = new URL(form.baseUrl);
      if (!["http:", "https:"].includes(url.protocol) || url.username || url.password || /\s/.test(form.baseUrl)) {
        errors.push("Base URL must be an HTTP or HTTPS URL without embedded credentials or whitespace.");
      }
    } catch {
      errors.push("Enter a valid HTTP or HTTPS base URL.");
    }
  }
  return errors;
}

export default function AdminApiFormPage() {
  const { apiId } = useParams();
  const navigate = useNavigate();
  const editing = Boolean(apiId);
  const validId = !editing || isValidId(apiId);
  const [form, setForm] = useState(EMPTY_FORM);
  const [loading, setLoading] = useState(editing);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");
  const [fieldErrors, setFieldErrors] = useState([]);
  const [validationErrors, setValidationErrors] = useState([]);

  useEffect(() => {
    let active = true;
    if (!editing) {
      setLoading(false);
      return undefined;
    }
    if (!validId) {
      setLoading(false);
      setError("Enter a valid API ID.");
      return undefined;
    }
    setLoading(true);
    setError("");
    apiClient.get(`/api/apis/${apiId}`)
      .then(({ data }) => {
        if (active) {
          setForm({
            name: data.name || "",
            description: data.description || "",
            baseUrl: data.baseUrl || "",
            endpoint: data.endpoint || "",
            httpMethod: data.httpMethod || "GET",
            status: data.status || "",
          });
        }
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
  }, [apiId, editing, validId]);

  function changeField(event) {
    const { name, value } = event.target;
    setForm((current) => ({ ...current, [name]: name === "status" ? value.toUpperCase() : value }));
  }

  async function submitForm(event) {
    event.preventDefault();
    const errors = validateForm(form);
    setValidationErrors(errors);
    setError("");
    setFieldErrors([]);
    if (errors.length) return;

    setSaving(true);
    const payload = {
      name: form.name.trim(),
      description: form.description.trim(),
      baseUrl: form.baseUrl.trim(),
      endpoint: form.endpoint.trim(),
      httpMethod: form.httpMethod,
      status: form.status.trim().toUpperCase(),
    };
    try {
      const response = editing
        ? await apiClient.put(`/api/apis/${apiId}`, payload)
        : await apiClient.post("/api/apis", payload);
      navigate(`/admin/apis/${response.data.apiId}`);
    } catch (requestError) {
      setError(getErrorMessage(requestError));
      setFieldErrors(getFieldErrors(requestError));
    } finally {
      setSaving(false);
    }
  }

  return (
    <div className="admin-resource-page">
      <header className="admin-resource-header">
        <div>
          <p className="admin-eyebrow">API Catalog</p>
          <h1>{editing ? "Edit API" : "Create API"}</h1>
          <p>API status is separate from the lifecycle status managed on the details page.</p>
        </div>
        <Link className="admin-secondary-button" to="/admin/apis">Back to Catalog</Link>
      </header>
      {loading ? (
        <section className="admin-panel"><p className="admin-state-message" role="status">Loading API…</p></section>
      ) : error && !form.name && editing ? (
        <section className="admin-panel"><div className="admin-alert admin-alert--error" role="alert">{error}</div></section>
      ) : !validId ? (
        <section className="admin-panel"><div className="admin-alert admin-alert--error" role="alert">Enter a valid API ID.</div></section>
      ) : (
        <form className="admin-panel admin-form" onSubmit={submitForm} noValidate>
          {error && <div className="admin-alert admin-alert--error" role="alert">{error}</div>}
          {validationErrors.length > 0 && (
            <div className="admin-alert admin-alert--error" role="alert">
              <ul>{validationErrors.map((message) => <li key={message}>{message}</li>)}</ul>
            </div>
          )}
          {fieldErrors.length > 0 && (
            <div className="admin-alert admin-alert--error" role="alert">
              <ul>{fieldErrors.map((message) => <li key={message}>{message}</li>)}</ul>
            </div>
          )}
          <label>
            <span>Name</span>
            <input name="name" maxLength="100" required value={form.name} onChange={changeField} />
          </label>
          <label>
            <span>Description</span>
            <textarea name="description" rows="4" maxLength="500" value={form.description} onChange={changeField} />
          </label>
          <label>
            <span>Base URL</span>
            <input name="baseUrl" maxLength="255" required value={form.baseUrl} onChange={changeField} placeholder="https://api.example.com" />
          </label>
          <label>
            <span>Endpoint</span>
            <input name="endpoint" maxLength="100" required value={form.endpoint} onChange={changeField} placeholder="/v1/resources" />
          </label>
          <label>
            <span>HTTP method</span>
            <select name="httpMethod" value={form.httpMethod} onChange={changeField}>
              {HTTP_METHODS.map((method) => <option key={method} value={method}>{method}</option>)}
            </select>
          </label>
          <label>
            <span>API status</span>
            <input name="status" maxLength="20" required value={form.status} onChange={changeField} />
            <small>Use an uppercase status identifier; lifecycle is managed separately.</small>
          </label>
          <div className="admin-form-actions">
            <button className="admin-primary-button" type="submit" disabled={saving}>
              {saving ? "Saving…" : editing ? "Save changes" : "Create API"}
            </button>
            <Link className="admin-secondary-button" to="/admin/apis">Cancel</Link>
          </div>
        </form>
      )}
    </div>
  );
}
