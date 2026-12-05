import { Navigate, Outlet } from "react-router-dom";
import { useAuth } from "../auth/AuthContext.jsx";

export default function RoleRoute({ allowedRoles }) {
  const { hasAnyRole } = useAuth();

  // Client-side role checks only control navigation; the backend remains authoritative.
  return hasAnyRole(allowedRoles)
    ? <Outlet />
    : <Navigate to="/unauthorized" replace />;
}
