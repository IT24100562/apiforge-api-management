import { useEffect, useState } from "react";
import { Link, useNavigate, useParams } from "react-router-dom";
import apiClient from "../api/apiClient";

function getErrorMessage(error) {
  return error.response?.data?.message || error.message || "Unable to save the user.";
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

export default function AdminUserFormPage() {
  const { userId } = useParams();
  const navigate = useNavigate();
  const editing = Boolean(userId);
  const validId = !editing || isValidId(userId);
  const [roles, setRoles] = useState([]);
  const [form, setForm] = useState({
    fullName: "",
    email: "",
    password: "",
    enabled: true,
    roleNames: [],
  });
  const [loading, setLoading] = useState(true);
  const [saving, setSaving] = useState(false);
  const [error, setError] = useState("");
  const [fieldErrors, setFieldErrors] = useState([]);
  const [validationErrors, setValidationErrors] = useState([]);

  useEffect(() => {
    let active = true;
    if (!validId) {
      setLoading(false);
      setError("Enter a valid user ID.");
      return undefined;
    }
    setLoading(true);
    setError("");
    const requests = [apiClient.get("/api/roles")];
    if (editing) requests.push(apiClient.get(`/api/users/${userId}`));
    Promise.allSettled(requests).then((results) => {
      if (!active) return;
      const rolesResult = results[0];
      if (rolesResult.status === "fulfilled" && Array.isArray(rolesResult.value.data)) {
        setRoles(rolesResult.value.data);
      } else {
        setError(rolesResult.status === "rejected"
          ? getErrorMessage(rolesResult.reason)
          : "The roles response was not in the expected format.");
      }
      if (editing) {
        const userResult = results[1];
        if (userResult.status === "fulfilled") {
          const user = userResult.value.data;
          setForm({
            fullName: user.fullName || "",
            email: user.email || "",
            password: "",
            enabled: Boolean(user.enabled),
            roleNames: Array.isArray(user.roles) ? user.roles : [],
          });
        } else {
          setError(getErrorMessage(userResult.reason));
        }
      }
    }).finally(() => {
      if (active) setLoading(false);
    });
    return () => {
      active = false;
    };
  }, [editing, userId, validId]);

  function changeField(event) {
    const { name, value, checked, type } = event.target;
    setForm((current) => ({ ...current, [name]: type === "checkbox" ? checked : value }));
  }

  function toggleRole(roleName) {
    setForm((current) => ({
      ...current,
      roleNames: current.roleNames.includes(roleName)
        ? current.roleNames.filter((name) => name !== roleName)
        : [...current.roleNames, roleName],
    }));
  }

  async function submitForm(event) {
    event.preventDefault();
    const errors = [];
    if (!form.fullName.trim() || form.fullName.length > 120) errors.push("Full name is required and must be 120 characters or fewer.");
    if (!form.email.trim() || form.email.length > 190 || !/^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(form.email.trim())) {
      errors.push("Enter a valid email address up to 190 characters.");
    }
    if (!editing && (form.password.length < 12 || form.password.length > 72)) {
      errors.push("Password must contain 12 to 72 characters.");
    }
    if (editing && form.password && (form.password.length < 12 || form.password.length > 72)) {
      errors.push("A new password must contain 12 to 72 characters.");
    }
    if (form.password && new TextEncoder().encode(form.password).length > 72) {
      errors.push("Password must not exceed the backend's 72-byte BCrypt limit.");
    }
    if (form.roleNames.length < 1 || form.roleNames.length > 20) {
      errors.push("Select at least one role (up to 20).");
    }
    setValidationErrors(errors);
    setError("");
    setFieldErrors([]);
    if (errors.length) return;

    setSaving(true);
    const body = {
      fullName: form.fullName.trim(),
      email: form.email.trim(),
      roleNames: form.roleNames,
    };
    if (editing) {
      body.enabled = form.enabled;
      if (form.password) body.password = form.password;
    } else {
      body.password = form.password;
    }
    try {
      if (editing) {
        await apiClient.put(`/api/users/${userId}`, body);
      } else {
        await apiClient.post("/api/users", body);
      }
      navigate("/admin/users");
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
          <p className="admin-eyebrow">Users &amp; Roles</p>
          <h1>{editing ? "Edit User" : "Create User"}</h1>
          <p>Role and account changes are validated by the backend, including administrator safety rules.</p>
        </div>
        <Link className="admin-secondary-button" to="/admin/users">Back to Users</Link>
      </header>
      {loading ? (
        <section className="admin-panel"><p className="admin-state-message" role="status">Loading user information…</p></section>
      ) : !validId || (editing && error && !form.email) ? (
        <section className="admin-panel"><div className="admin-alert admin-alert--error" role="alert">{error || "Enter a valid user ID."}</div></section>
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
            <span>Full name</span>
            <input name="fullName" maxLength="120" required value={form.fullName} onChange={changeField} />
          </label>
          <label>
            <span>Email</span>
            <input name="email" type="email" maxLength="190" required value={form.email} onChange={changeField} />
          </label>
          <label>
            <span>{editing ? "New password (leave blank to keep current)" : "Password"}</span>
            <input
              name="password"
              type="password"
              minLength="12"
              maxLength="72"
              required={!editing}
              autoComplete="new-password"
              value={form.password}
              onChange={changeField}
            />
            <small>Backend requires at least 12 characters and limits BCrypt input to 72 bytes.</small>
          </label>
          {editing && (
            <label className="admin-checkbox-label">
              <input name="enabled" type="checkbox" checked={form.enabled} onChange={changeField} />
              <span>Account enabled</span>
            </label>
          )}
          <fieldset className="admin-role-fieldset">
            <legend>Roles</legend>
            {roles.length === 0 ? (
              <p className="admin-inline-note">No roles are available.</p>
            ) : (
              <div className="admin-checkbox-grid">
                {roles.map((role) => (
                  <label className="admin-checkbox-label" key={role.roleId}>
                    <input
                      type="checkbox"
                      checked={form.roleNames.includes(role.name)}
                      onChange={() => toggleRole(role.name)}
                    />
                    <span>{role.name}</span>
                  </label>
                ))}
              </div>
            )}
          </fieldset>
          <div className="admin-form-actions">
            <button className="admin-primary-button" type="submit" disabled={saving || roles.length === 0}>
              {saving ? "Saving…" : editing ? "Save changes" : "Create user"}
            </button>
            <Link className="admin-secondary-button" to="/admin/users">Cancel</Link>
          </div>
        </form>
      )}
    </div>
  );
}
