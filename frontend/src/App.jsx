import { Navigate, Route, Routes } from "react-router-dom";
import { useAuth } from "./auth/AuthContext.jsx";
import AdminApiCatalogPage from "./pages/AdminApiCatalogPage.jsx";
import AdminApiDetailsPage from "./pages/AdminApiDetailsPage.jsx";
import AdminApiFormPage from "./pages/AdminApiFormPage.jsx";
import AdminPortalLayout from "./layouts/AdminPortalLayout.jsx";
import AdminLogsPage from "./pages/AdminLogsPage.jsx";
import AdminPlanFormPage from "./pages/AdminPlanFormPage.jsx";
import AdminPlansPage from "./pages/AdminPlansPage.jsx";
import AdminSubscriptionDetailsPage from "./pages/AdminSubscriptionDetailsPage.jsx";
import AdminSubscriptionsPage from "./pages/AdminSubscriptionsPage.jsx";
import AdminUserFormPage from "./pages/AdminUserFormPage.jsx";
import AdminUsersPage from "./pages/AdminUsersPage.jsx";
import DeveloperPortalLayout from "./layouts/DeveloperPortalLayout.jsx";
import AdminHomePage from "./pages/AdminHomePage.jsx";
import DeveloperApiCatalogPage from "./pages/DeveloperApiCatalogPage.jsx";
import DeveloperApiDetailsPage from "./pages/DeveloperApiDetailsPage.jsx";
import DeveloperApiKeysPage from "./pages/DeveloperApiKeysPage.jsx";
import DeveloperHomePage from "./pages/DeveloperHomePage.jsx";
import DeveloperSubscriptionsPage from "./pages/DeveloperSubscriptionsPage.jsx";
import DeveloperUsagePage from "./pages/DeveloperUsagePage.jsx";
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
            <Route path="apis" element={<AdminApiCatalogPage />} />
            <Route path="apis/new" element={<AdminApiFormPage />} />
            <Route path="apis/:apiId/edit" element={<AdminApiFormPage />} />
            <Route path="apis/:apiId" element={<AdminApiDetailsPage />} />
            <Route path="subscriptions" element={<AdminSubscriptionsPage />} />
            <Route path="subscriptions/:subscriptionId" element={<AdminSubscriptionDetailsPage />} />
            <Route path="plans" element={<AdminPlansPage />} />
            <Route path="plans/new" element={<AdminPlanFormPage />} />
            <Route path="plans/:planId/edit" element={<AdminPlanFormPage />} />
            <Route path="users" element={<AdminUsersPage />} />
            <Route path="users/new" element={<AdminUserFormPage />} />
            <Route path="users/:userId/edit" element={<AdminUserFormPage />} />
            <Route path="logs" element={<AdminLogsPage />} />
            <Route path="*" element={<NotFoundPage />} />
          </Route>
        </Route>

        <Route element={<RoleRoute allowedRoles={["ROLE_DEVELOPER"]} />}>
          <Route path="/developer" element={<DeveloperPortalLayout />}>
            <Route index element={<DeveloperHomePage />} />
            <Route path="apis" element={<DeveloperApiCatalogPage />} />
            <Route path="apis/:apiId" element={<DeveloperApiDetailsPage />} />
            <Route path="api-keys" element={<DeveloperApiKeysPage />} />
            <Route path="usage" element={<DeveloperUsagePage />} />
            <Route path="subscriptions" element={<DeveloperSubscriptionsPage />} />
            <Route path="*" element={<NotFoundPage />} />
          </Route>
        </Route>
      </Route>

      <Route path="*" element={<NotFoundPage />} />
    </Routes>
  );
}
