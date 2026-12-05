import PortalLayout from "../components/PortalLayout.jsx";

const navigation = [
  { to: "/developer", label: "Overview" },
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
