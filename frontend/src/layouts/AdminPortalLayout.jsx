import PortalLayout from "../components/PortalLayout.jsx";

const navigation = [
  { to: "/admin", label: "Overview" },
  { to: "/admin/apis", label: "API Catalog" },
  { to: "/admin/subscriptions", label: "Subscriptions" },
  { to: "/admin/plans", label: "Plans" },
  { to: "/admin/users", label: "Users & Roles" },
  { to: "/admin/logs", label: "Request & Audit Logs" },
];

export default function AdminPortalLayout() {
  return (
    <PortalLayout
      title="Admin"
      homePath="/admin"
      navigation={navigation}
    />
  );
}
