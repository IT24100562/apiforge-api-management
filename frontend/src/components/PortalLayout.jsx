import { Link, NavLink, Outlet } from "react-router-dom";
import { useAuth } from "../auth/AuthContext.jsx";

export default function PortalLayout({ title, homePath, navigation }) {
  const { logout } = useAuth();

  return (
    <div className="portal-shell">
      <aside className="sidebar">
        <Link className="brand" to={homePath}>
          <span className="brand-mark">AF</span>
          <span className="brand-copy">
            <strong>APIForge</strong>
            <small>API MANAGEMENT</small>
          </span>
        </Link>

        <div className="sidebar-divider" />

        <p className="sidebar-label">{title} workspace</p>

        <nav className="side-navigation" aria-label={`${title} navigation`}>
          {navigation.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.to === homePath}
              className={({ isActive }) =>
                isActive ? "nav-link active" : "nav-link"
              }
            >
              <span className="nav-indicator" aria-hidden="true" />
              {item.label}
            </NavLink>
          ))}
        </nav>

        <div className="sidebar-footer">
          <div className="sidebar-role">
            <span className="role-avatar">{title.charAt(0)}</span>
            <span>
              <strong>{title} portal</strong>
              <small>Authenticated session</small>
            </span>
          </div>

          <button className="logout-button" onClick={logout} type="button">
            <span aria-hidden="true">↪</span>
            Sign out
          </button>
        </div>
      </aside>

      <main className="portal-main">
        <header className="topbar">
          <div>
            <span className="topbar-eyebrow">API MANAGEMENT</span>
            <strong>{title} workspace</strong>
          </div>
          <span className="status-pill">
            <span className="status-dot" />
            Connected
          </span>
        </header>

        <section className="page-content">
          <Outlet />
        </section>
      </main>
    </div>
  );
}
