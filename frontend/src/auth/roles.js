export const ADMIN_ROLE = "ROLE_ADMIN";
export const DEVELOPER_ROLE = "ROLE_DEVELOPER";

export function getPortalPath(authorities = []) {
  if (authorities.includes(ADMIN_ROLE)) {
    return "/admin";
  }
  if (authorities.includes(DEVELOPER_ROLE)) {
    return "/developer";
  }
  return null;
}
