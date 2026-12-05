import { createContext, useCallback, useContext, useEffect, useMemo, useState } from "react";
import { loginRequest } from "./authService.js";
import {
  clearAccessToken,
  decodeJwtClaims,
  getValidStoredAccessToken,
  storeAccessToken,
} from "./tokenStorage.js";

const AuthContext = createContext(null);

export function AuthProvider({ children }) {
  const [accessToken, setAccessToken] = useState(getValidStoredAccessToken);

  const claims = useMemo(
    () => accessToken ? decodeJwtClaims(accessToken) : null,
    [accessToken],
  );
  const authorities = Array.isArray(claims?.authorities) ? claims.authorities : [];
  const isAuthenticated = Boolean(
    accessToken && Number.isFinite(claims?.exp) && claims.exp * 1000 > Date.now(),
  );

  const logout = useCallback(() => {
    clearAccessToken();
    setAccessToken(null);
  }, []);

  const login = useCallback(async (email, password) => {
    const result = await loginRequest({ email, password });
    const tokenClaims = result?.accessToken
      ? decodeJwtClaims(result.accessToken)
      : null;

    if (
      result?.tokenType?.toLowerCase() !== "bearer"
      || !tokenClaims
      || !Number.isFinite(tokenClaims.exp)
      || !Array.isArray(tokenClaims.authorities)
    ) {
      throw new Error("The login response did not contain a valid bearer token.");
    }

    storeAccessToken(result.accessToken);
    setAccessToken(result.accessToken);
    return tokenClaims.authorities;
  }, []);

  useEffect(() => {
    if (!isAuthenticated || !claims?.exp) {
      return undefined;
    }

    const timeoutId = window.setTimeout(
      logout,
      Math.max(0, claims.exp * 1000 - Date.now()),
    );
    return () => window.clearTimeout(timeoutId);
  }, [claims?.exp, isAuthenticated, logout]);

  const value = useMemo(() => ({
    accessToken: isAuthenticated ? accessToken : null,
    authorities,
    isAuthenticated,
    hasAnyRole: (roles) => roles.some((role) => authorities.includes(role)),
    login,
    logout,
  }), [accessToken, authorities, isAuthenticated, login, logout]);

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
}

export function useAuth() {
  const context = useContext(AuthContext);
  if (!context) {
    throw new Error("useAuth must be used within an AuthProvider.");
  }
  return context;
}
