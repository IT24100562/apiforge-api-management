package com.apiforge.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;

import java.time.LocalDateTime;

@Entity
@Table(name = "api_request_logs", indexes = {
        @Index(name = "idx_request_logs_created_at", columnList = "created_at"),
        @Index(name = "idx_request_logs_status_created", columnList = "status_code, created_at")
})
public class ApiRequestLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long logId;

    @Column(length = 190)
    private String username;

    @Column(name = "http_method", nullable = false, length = 10)
    private String httpMethod;

    @Column(nullable = false, length = 2048)
    private String path;

    @Column(name = "status_code", nullable = false)
    private int statusCode;

    @Column(name = "duration_ms", nullable = false)
    private long durationMs;

    @Column(name = "client_ip", length = 45)
    private String clientIp;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    protected ApiRequestLog() {
    }

    public ApiRequestLog(String username, String httpMethod, String path, int statusCode,
                         long durationMs, String clientIp) {
        this.username = username;
        this.httpMethod = httpMethod;
        this.path = path;
        this.statusCode = statusCode;
        this.durationMs = durationMs;
        this.clientIp = clientIp;
    }

    public Long getLogId() {
        return logId;
    }

    public String getUsername() {
        return username;
    }

    public String getHttpMethod() {
        return httpMethod;
    }

    public String getPath() {
        return path;
    }

    public int getStatusCode() {
        return statusCode;
    }

    public long getDurationMs() {
        return durationMs;
    }

    public String getClientIp() {
        return clientIp;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
