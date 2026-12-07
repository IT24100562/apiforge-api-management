# syntax=docker/dockerfile:1
#
# Multi-stage Dockerfile for the APIForge frontend (React 18 + Vite).
#
# Stage 1 "builder": installs dependencies and builds the Vite production bundle.
# Stage 2 "runner":  serves the production dist with Nginx.
#
# The bundle addresses the API through a relative path (/api) so browser
# requests go to the same origin (Nginx) and are reverse-proxied to the
# backend container. No public backend URL is baked into the bundle.

# ---------------------------------------------------------------------------
# Stage 1: build
# ---------------------------------------------------------------------------
FROM node:20-alpine AS builder
WORKDIR /app

COPY package.json package-lock.json ./
RUN npm ci

COPY vite.config.js index.html ./
COPY src src

# Relative API base URL: the Nginx runner proxies /api to the backend.
ENV VITE_API_BASE_URL=/

RUN npm run build

# ---------------------------------------------------------------------------
# Stage 2: runtime
# ---------------------------------------------------------------------------
FROM nginxinc/nginx-unprivileged:alpine AS runner

COPY --from=builder /app/dist /usr/share/nginx/html
COPY nginx.conf /etc/nginx/conf.d/default.conf

HEALTHCHECK --interval=30s --timeout=5s --start-period=10s --retries=3 \
  CMD wget --spider -q http://127.0.0.1:8080/ || exit 1

EXPOSE 8080
ENTRYPOINT ["nginx", "-g", "daemon off;"]
