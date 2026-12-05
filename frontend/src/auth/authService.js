import apiClient from "../api/apiClient.js";

export async function loginRequest(credentials) {
  const response = await apiClient.post("/api/auth/login", credentials);
  return response.data;
}
