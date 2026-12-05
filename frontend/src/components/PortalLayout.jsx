import { Link, NavLink, Outlet } from "react-router-dom";
import { useAuth } from "../auth/AuthContext.jsx";

export default function PortalLayout({ title, homePath, navigation }) {
  const { logout } = useAuth();

  return (
    <div className="portal-shell">
      <aside className="sidebar">
        <Link className="brand" to={homePath}>APIForge</Link>
        <p className="sidebar-label">{title} portal</p>
        <nav className="side-navigation" aria-label={`${title} navigation`}>
          {navigation.map((item) => (
            <NavLink
              key={item.to}
              to={item.to}
              end={item.to === homePath}
              className={({ isActive }) => isActive ? "nav-link active" : "nav-link"}
            >
              {item.label}
            </NavLink>
          ))}
        </nav>
        <button className="logout-button" onClick={logout} type="button">
          Sign out
        </button>
      </aside>

      <main className="portal-main">
        <header className="topbar">
          <span>{title} portal</span>
          <span className="status-pill">Connected session</span>
        </header>
        <section className="page-content">
          <Outlet />
        </section>
      </main>
    </div>
  );
}
