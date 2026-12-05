import { useEffect, useState } from "react";
import { Link } from "react-router-dom";
import apiClient from "../api/apiClient";

const PAGE_SIZE = 20;
const BUILT_IN_ROLES = ["ADMIN", "DEVELOPER"];

function getErrorMessage(error) {
  return error.response?.data?.message || error.message || "The request could not be completed.";
}

export default function AdminUsersPage() {
  const [page, setPage] = useState(0);
  const [userPage, setUserPage] = useState(null);
  const [roles, setRoles] = useState([]);
  const [loadingUsers, setLoadingUsers] = useState(true);
  const [loadingRoles, setLoadingRoles] = useState(true);
  const [usersError, setUsersError] = useState("");
  const [rolesError, setRolesError] = useState("");
  const [actionError, setActionError] = useState("");
  const [roleName, setRoleName] = useState("");
  const [roleEdits, setRoleEdits] = useState({});
  const [roleSaving, setRoleSaving] = useState(false);
  const [userActionId, setUserActionId] = useState(null);

  useEffect(() => {
    let active = true;
    setLoadingUsers(true);
    setUsersError("");
    apiClient.get("/api/users", { params: { page, size: PAGE_SIZE } })
      .then(({ data }) => {
        if (!Array.isArray(data?.content)) throw new Error("The users response was not in the expected format.");
        if (active) setUserPage(data);
      })
      .catch((requestError) => {
        if (active) setUsersError(getErrorMessage(requestError));
      })
      .finally(() => {
        if (active) setLoadingUsers(false);
      });
    return () => {
      active = false;
    };
  }, [page]);

  useEffect(() => {
    let active = true;
    setLoadingRoles(true);
    setRolesError("");
    apiClient.get("/api/roles")
      .then(({ data }) => {
        if (!Array.isArray(data)) throw new Error("The roles response was not in the expected format.");
        if (active) {
          setRoles(data);
          setRoleEdits(Object.fromEntries(data.map((role) => [role.roleId, role.name])));
        }
      })
      .catch((requestError) => {
        if (active) setRolesError(getErrorMessage(requestError));
      })
      .finally(() => {
        if (active) setLoadingRoles(false);
      });
    return () => {
      active = false;
    };
  }, []);

  async function createRole(event) {
    event.preventDefault();
    const name = roleName.trim().toUpperCase();
    if (!/^[A-Z][A-Z0-9_-]{0,49}$/.test(name)) {
      setActionError("Role names must start with a letter and contain only uppercase letters, numbers, underscores, or hyphens (up to 50 characters).");
      return;
    }
    setRoleSaving(true);
    setActionError("");
    try {
      const { data } = await apiClient.post("/api/roles", { name });
      setRoles((current) => [...current, data].sort((a, b) => a.name.localeCompare(b.name)));
      setRoleEdits((current) => ({ ...current, [data.roleId]: data.name }));
      setRoleName("");
    } catch (requestError) {
      setActionError(getErrorMessage(requestError));
    } finally {
      setRoleSaving(false);
    }
  }

  async function updateRole(role) {
    const name = String(roleEdits[role.roleId] || "").trim().toUpperCase();
    if (!/^[A-Z][A-Z0-9_-]{0,49}$/.test(name)) {
      setActionError("Role names must start with a letter and contain only uppercase letters, numbers, underscores, or hyphens (up to 50 characters).");
      return;
    }
    setRoleSaving(true);
    setActionError("");
    try {
      const { data } = await apiClient.put(`/api/roles/${role.roleId}`, { name });
      setRoles((current) => current.map((item) => item.roleId === role.roleId ? data : item).sort((a, b) => a.name.localeCompare(b.name)));
      setRoleEdits((current) => ({ ...current, [role.roleId]: data.name }));
    } catch (requestError) {
      setActionError(getErrorMessage(requestError));
    } finally {
      setRoleSaving(false);
    }
  }

  async function deleteRole(role) {
    if (BUILT_IN_ROLES.includes(role.name)) return;
    if (!window.confirm(`Delete role ${role.name}? Roles assigned to users cannot be deleted.`)) return;
    setActionError("");
    setRoleSaving(true);
    try {
      await apiClient.delete(`/api/roles/${role.roleId}`);
      setRoles((current) => current.filter((item) => item.roleId !== role.roleId));
      setRoleEdits((current) => {
        const next = { ...current };
        delete next[role.roleId];
        return next;
      });
    } catch (requestError) {
      setActionError(getErrorMessage(requestError));
    } finally {
      setRoleSaving(false);
    }
  }

  async function deactivateUser(user) {
    if (!window.confirm(`Deactivate ${user.email}? This does not permanently delete the account.`)) return;
    setActionError("");
    setUserActionId(user.userId);
    try {
      await apiClient.delete(`/api/users/${user.userId}`);
      setUserPage((current) => current && ({
        ...current,
        content: current.content.map((item) => item.userId === user.userId ? { ...item, enabled: false } : item),
      }));
    } catch (requestError) {
      setActionError(getErrorMessage(requestError));
    } finally {
      setUserActionId(null);
    }
  }

  return (
    <div className="admin-resource-page">
      <header className="admin-resource-header">
        <div>
          <p className="admin-eyebrow">Administration</p>
          <h1>Users &amp; Roles</h1>
          <p>Review actual user roles and account status, and manage supported role assignments.</p>
        </div>
        <Link className="admin-primary-button" to="/admin/users/new">Create user</Link>
      </header>

      {actionError && <div className="admin-alert admin-alert--error" role="alert">{actionError}</div>}

      <section className="admin-panel" aria-labelledby="admin-users-title">
        <div className="admin-panel-heading">
          <div>
            <h2 id="admin-users-title">Users</h2>
            <p>{userPage ? `${userPage.totalElements} total` : "User accounts"}</p>
          </div>
        </div>
        {usersError && <div className="admin-alert admin-alert--error" role="alert">{usersError}</div>}
        {loadingUsers ? (
          <p className="admin-state-message" role="status">Loading users…</p>
        ) : !usersError && (userPage?.content || []).length === 0 ? (
          <p className="admin-state-message">No users were found.</p>
        ) : !usersError ? (
          <div className="admin-table-scroll">
            <table className="admin-data-table">
              <thead>
                <tr>
                  <th scope="col">User</th>
                  <th scope="col">Roles</th>
                  <th scope="col">Status</th>
                  <th scope="col">Created</th>
                  <th scope="col">Actions</th>
                </tr>
              </thead>
              <tbody>
                {userPage.content.map((user) => (
                  <tr key={user.userId}>
                    <td>
                      <strong>{user.fullName}</strong>
                      <span className="admin-table-secondary">{user.email}</span>
                    </td>
                    <td>
                      <div className="admin-badge-list">
                        {(user.roles || []).map((role) => <span className="admin-method-badge" key={role}>{role}</span>)}
                      </div>
                    </td>
                    <td><span className={`admin-status-badge ${user.enabled ? "admin-status--active" : "admin-status--inactive"}`}>{user.enabled ? "Enabled" : "Disabled"}</span></td>
                    <td>{user.createdAt ? new Date(user.createdAt).toLocaleDateString() : "—"}</td>
                    <td>
                      <div className="admin-row-actions">
                        <Link className="admin-text-link" to={`/admin/users/${user.userId}/edit`}>Edit</Link>
                        {user.enabled && (
                          <button
                            className="admin-text-button admin-text-button--danger"
                            type="button"
                            disabled={userActionId === user.userId}
                            onClick={() => deactivateUser(user)}
                          >
                            {userActionId === user.userId ? "Updating…" : "Deactivate"}
                          </button>
                        )}
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        ) : null}
        {!loadingUsers && !usersError && userPage && userPage.totalPages > 1 && (
          <nav className="admin-pagination" aria-label="User pagination">
            <button className="admin-secondary-button" type="button" disabled={userPage.first} onClick={() => setPage((current) => Math.max(0, current - 1))}>Previous</button>
            <span>Page {userPage.number + 1} of {userPage.totalPages}</span>
            <button className="admin-secondary-button" type="button" disabled={userPage.last} onClick={() => setPage((current) => current + 1)}>Next</button>
          </nav>
        )}
      </section>

      <section className="admin-panel" aria-labelledby="admin-roles-title">
        <div className="admin-panel-heading">
          <div><h2 id="admin-roles-title">Roles</h2><p>Role changes follow backend restrictions for built-in or assigned roles.</p></div>
        </div>
        {rolesError && <div className="admin-alert admin-alert--error" role="alert">{rolesError}</div>}
        {loadingRoles ? (
          <p className="admin-state-message" role="status">Loading roles…</p>
        ) : !rolesError && (
          <>
            <form className="admin-inline-form" onSubmit={createRole}>
              <label>
                <span>New role name</span>
                <input maxLength="50" value={roleName} onChange={(event) => setRoleName(event.target.value)} placeholder="SUPPORT" />
              </label>
              <button className="admin-secondary-button" type="submit" disabled={roleSaving}>Create role</button>
            </form>
            {roles.length === 0 ? (
              <p className="admin-state-message">No roles were returned.</p>
            ) : (
              <div className="admin-role-list">
                {roles.map((role) => {
                  const builtIn = BUILT_IN_ROLES.includes(role.name);
                  return (
                    <div className="admin-role-row" key={role.roleId}>
                      <label>
                        <span className="sr-only">Role name for role {role.roleId}</span>
                        <input
                          maxLength="50"
                          disabled={builtIn}
                          value={roleEdits[role.roleId] ?? role.name}
                          onChange={(event) => setRoleEdits((current) => ({ ...current, [role.roleId]: event.target.value }))}
                        />
                      </label>
                      {builtIn ? (
                        <span className="admin-inline-note">Built-in</span>
                      ) : (
                        <>
                          <button className="admin-text-button" type="button" disabled={roleSaving} onClick={() => updateRole(role)}>Rename</button>
                          <button className="admin-text-button admin-text-button--danger" type="button" disabled={roleSaving} onClick={() => deleteRole(role)}>Delete</button>
                        </>
                      )}
                    </div>
                  );
                })}
              </div>
            )}
          </>
        )}
      </section>
    </div>
  );
}
