import PortalLayout from "../components/PortalLayout.jsx";

const navigation = [
  { to: "/developer", label: "Overview" },
  { to: "/developer/apis", label: "API Catalog" },
  { to: "/developer/api-keys", label: "API Keys" },
  { to: "/developer/usage", label: "Usage Analytics" },
  { to: "/developer/subscriptions", label: "Subscriptions" },
];

export default function DeveloperPortalLayout() {
  return (
    <PortalLayout
      title="Developer"
      homePath="/developer"
      navigation={navigation}
    />
  );
}
