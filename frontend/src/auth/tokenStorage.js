const ACCESS_TOKEN_KEY = "apiforge.accessToken";

export function decodeJwtClaims(token) {
  try {
    const payload = token.split(".")[1];
    if (!payload) {
      return null;
    }

    const base64 = payload.replace(/-/g, "+").replace(/_/g, "/");
    const paddedBase64 = base64.padEnd(Math.ceil(base64.length / 4) * 4, "=");
    const bytes = Uint8Array.from(window.atob(paddedBase64), (character) =>
      character.charCodeAt(0),
    );
    return JSON.parse(new TextDecoder().decode(bytes));
  } catch {
    return null;
  }
}

export function getAccessToken() {
  return window.sessionStorage.getItem(ACCESS_TOKEN_KEY);
}

export function getValidStoredAccessToken() {
  const token = getAccessToken();
  if (!token) {
    return null;
  }

  const claims = decodeJwtClaims(token);
  if (!claims || !Number.isFinite(claims.exp) || claims.exp * 1000 <= Date.now()) {
    clearAccessToken();
    return null;
  }

  return token;
}

export function storeAccessToken(token) {
  window.sessionStorage.setItem(ACCESS_TOKEN_KEY, token);
}

export function clearAccessToken() {
  window.sessionStorage.removeItem(ACCESS_TOKEN_KEY);
}
