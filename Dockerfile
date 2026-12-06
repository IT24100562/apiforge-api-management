# syntax=docker/dockerfile:1
#
# Multi-stage Dockerfile for the APIForge backend (Spring Boot 4.2.0, Java 21).
#
# Stage 1 "builder": compiles the application with the Maven wrapper and JDK 21.
# Stage 2 "runner":  runs the packaged jar on a minimal JRE 21 image as a
#                  non-root user.

# ---------------------------------------------------------------------------
# Stage 1: build
# ---------------------------------------------------------------------------
FROM eclipse-temurin:21-jdk AS builder
WORKDIR /app

COPY .mvn .mvn
COPY mvnw mvnw.cmd pom.xml ./
RUN chmod +x mvnw

# Resolve and download dependencies in a dedicated layer for faster rebuilds.
RUN ./mvnw dependency:go-offline -q -DskipTests

COPY src src
RUN ./mvnw package -DskipTests -q

# ---------------------------------------------------------------------------
# Stage 2: runtime
# ---------------------------------------------------------------------------
FROM eclipse-temurin:21-jre AS runner
WORKDIR /app

RUN groupadd --system appuser \
    && useradd --system --gid appuser --create-home --shell /usr/sbin/nologin appuser

# curl is used by the container health check only.
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/*

HEALTHCHECK --interval=30s --timeout=10s --start-period=90s --retries=3 \
  CMD curl -sf http://localhost:8080/actuator/health/liveness || exit 1

COPY --from=builder /app/target/*.jar /app/app.jar
RUN chown -R appuser:appuser /app

USER appuser

EXPOSE 8080
ENTRYPOINT ["java", "-jar", "/app/app.jar"]