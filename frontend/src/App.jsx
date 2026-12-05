import { Navigate, Route, Routes } from "react-router-dom";
import { useAuth } from "./auth/AuthContext.jsx";
import AdminPortalLayout from "./layouts/AdminPortalLayout.jsx";
import DeveloperPortalLayout from "./layouts/DeveloperPortalLayout.jsx";
import AdminHomePage from "./pages/AdminHomePage.jsx";
import DeveloperHomePage from "./pages/DeveloperHomePage.jsx";
import LoginPage from "./pages/LoginPage.jsx";
import NotFoundPage from "./pages/NotFoundPage.jsx";
import UnauthorizedPage from "./pages/UnauthorizedPage.jsx";
import ProtectedRoute from "./routes/ProtectedRoute.jsx";
import RoleRoute from "./routes/RoleRoute.jsx";
import { getPortalPath } from "./auth/roles.js";

function PortalRedirect() {
  const { authorities, isAuthenticated } = useAuth();

  if (!isAuthenticated) {
    return <Navigate to="/login" replace />;
  }

  return <Navigate to={getPortalPath(authorities) ?? "/unauthorized"} replace />;
}

function LoginRoute() {
  const { authorities, isAuthenticated } = useAuth();

  return isAuthenticated
    ? <Navigate to={getPortalPath(authorities) ?? "/unauthorized"} replace />
    : <LoginPage />;
}

export default function App() {
  return (
    <Routes>
      <Route path="/" element={<PortalRedirect />} />
      <Route path="/login" element={<LoginRoute />} />
      <Route path="/unauthorized" element={<UnauthorizedPage />} />

      <Route element={<ProtectedRoute />}>
        <Route element={<RoleRoute allowedRoles={["ROLE_ADMIN"]} />}>
          <Route path="/admin" element={<AdminPortalLayout />}>
            <Route index element={<AdminHomePage />} />
            <Route path="*" element={<NotFoundPage />} />
          </Route>
        </Route>

        <Route element={<RoleRoute allowedRoles={["ROLE_DEVELOPER"]} />}>
          <Route path="/developer" element={<DeveloperPortalLayout />}>
            <Route index element={<DeveloperHomePage />} />
            <Route path="*" element={<NotFoundPage />} />
          </Route>
        </Route>
      </Route>

      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  );
}
