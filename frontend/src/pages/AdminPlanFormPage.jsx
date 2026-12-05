import { useEffect, useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import apiClient from "../api/apiClient";

const PLAN_CODES = ["FREE", "BASIC", "PREMIUM"];

function getErrorMessage(error) {
  return error.response?.data?.message || error.message || "Unable to save the plan.";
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

export default function AdminPlanFormPage() {
  const { planId } = useParams();
  const navigate = useNavigate();
  const editing = Boolean(planId);
  const validId = !editing || isValidId(planId);
  const [form, setForm] = useState({
    code: "FREE",
    name: "",
    description: "",
    dailyRequestLimit: "",
  });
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
      setError("Enter a valid plan ID.");
      return undefined;
    }
    setLoading(true);
    setError("");
    apiClient.get("/api/plans")
      .then(({ data }) => {
        if (!Array.isArray(data)) throw new Error("The plans response was not in the expected format.");
        const plan = data.find((item) => String(item.id) === planId);
        if (!plan) throw new Error("Plan not found.");
        if (active) {
          setForm({
            code: plan.code,
            name: plan.name || "",
            description: plan.description || "",
            dailyRequestLimit: String(plan.dailyRequestLimit),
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
  }, [editing, planId, validId]);

  function changeField(event) {
    setForm((current) => ({ ...current, [event.target.name]: event.target.value }));
  }

  async function submitForm(event) {
    event.preventDefault();
    const errors = [];
    if (!PLAN_CODES.includes(form.code)) errors.push("Select a supported plan code.");
    if (!form.name.trim() || form.name.length > 100) errors.push("Name is required and must be 100 characters or fewer.");
    if (form.description.length > 500) errors.push("Description must be 500 characters or fewer.");
    const limit = Number(form.dailyRequestLimit);
    if (!/^\d+$/.test(form.dailyRequestLimit) || !Number.isSafeInteger(limit) || limit <= 0) {
      errors.push("Daily request limit must be a positive whole number that can be represented safely.");
    }
    setValidationErrors(errors);
    setError("");
    setFieldErrors([]);
    if (errors.length) return;

    setSaving(true);
    const body = {
      name: form.name.trim(),
      description: form.description.trim(),
      dailyRequestLimit: limit,
    };
    try {
      if (editing) {
        await apiClient.put(`/api/plans/${planId}`, body);
      } else {
        await apiClient.post("/api/plans", { ...body, code: form.code });
      }
      navigate("/admin/plans");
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
          <p className="admin-eyebrow">Plans Management</p>
          <h1>{editing ? "Edit Plan" : "Create Plan"}</h1>
          <p>{editing ? "Plan code is immutable after creation." : "Choose one of the backend-supported plan codes."}</p>
        </div>
        <Link className="admin-secondary-button" to="/admin/plans">Back to Plans</Link>
      </header>
      {loading ? (
        <section className="admin-panel"><p className="admin-state-message" role="status">Loading plan…</p></section>
      ) : error && editing ? (
        <section className="admin-panel"><div className="admin-alert admin-alert--error" role="alert">{error}</div></section>
      ) : !validId ? (
        <section className="admin-panel"><div className="admin-alert admin-alert--error" role="alert">Enter a valid plan ID.</div></section>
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
            <span>Plan code</span>
            {editing ? (
              <input value={form.code} readOnly aria-readonly="true" />
            ) : (
              <select name="code" value={form.code} onChange={changeField}>
                {PLAN_CODES.map((code) => <option key={code} value={code}>{code}</option>)}
              </select>
            )}
          </label>
          <label>
            <span>Name</span>
            <input name="name" maxLength="100" required value={form.name} onChange={changeField} />
          </label>
          <label>
            <span>Description</span>
            <textarea name="description" rows="4" maxLength="500" value={form.description} onChange={changeField} />
          </label>
          <label>
            <span>Daily request limit</span>
            <input
              name="dailyRequestLimit"
              type="number"
              min="1"
              step="1"
              required
              value={form.dailyRequestLimit}
              onChange={changeField}
            />
            <small>Enter a positive whole-number limit.</small>
          </label>
          <div className="admin-form-actions">
            <button className="admin-primary-button" type="submit" disabled={saving}>
              {saving ? "Saving…" : editing ? "Save changes" : "Create plan"}
            </button>
            <Link className="admin-secondary-button" to="/admin/plans">Cancel</Link>
          </div>
        </form>
      )}
    </div>
  );
}
