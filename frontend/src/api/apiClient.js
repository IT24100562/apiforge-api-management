import axios from "axios";
import { getAccessToken } from "../auth/tokenStorage.js";

const apiClient = axios.create({
  baseURL: import.meta.env.VITE_API_BASE_URL || "http://localhost:8080",
  headers: {
    "Content-Type": "application/json",
  },
});

apiClient.interceptors.request.use((config) => {
  const requestUrl = (config.url || "").split("?")[0];
  const isLoginRequest = /(?:^|\/)api\/auth\/login\/?$/.test(requestUrl);

  if (isLoginRequest) {
    config.headers?.delete?.("Authorization");
    delete config.headers.Authorization;
    delete config.headers.authorization;
  } else {
    const token = getAccessToken();
    if (token) {
      config.headers.Authorization = `Bearer ${token}`;
    }
  }

  return config;
});

export default apiClient;
