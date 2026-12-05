import PortalLayout from "../components/PortalLayout.jsx";

const navigation = [
  { to: "/admin", label: "Overview" },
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
