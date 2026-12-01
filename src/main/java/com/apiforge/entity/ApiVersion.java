package com.apiforge.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.ForeignKey;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "api_versions",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_api_versions_api_version",
                columnNames = {"api_id", "version"}),
        indexes = @Index(name = "idx_api_versions_api_created", columnList = "api_id, created_at"))
public class ApiVersion {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "version_id")
    private Long versionId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "api_id",
            nullable = false,
            updatable = false,
            foreignKey = @ForeignKey(name = "fk_api_versions_api"))
    private Api api;

    @Column(nullable = false, length = 50, updatable = false)
    private String version;

    @Column(name = "release_notes", length = 2000, updatable = false)
    private String releaseNotes;

    @Column(nullable = false, length = 100, updatable = false)
    private String name;

    @Column(length = 500, updatable = false)
    private String description;

    @Column(name = "base_url", nullable = false, length = 255, updatable = false)
    private String baseUrl;

    @Column(nullable = false, length = 100, updatable = false)
    private String endpoint;

    @Column(name = "http_method", nullable = false, length = 10, updatable = false)
    private String httpMethod;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    protected ApiVersion() {
    }

    public ApiVersion(
            Api api,
            String version,
            String releaseNotes,
            String name,
            String description,
            String baseUrl,
            String endpoint,
            String httpMethod) {
        this.api = api;
        this.version = version;
        this.releaseNotes = releaseNotes;
        this.name = name;
        this.description = description;
        this.baseUrl = baseUrl;
        this.endpoint = endpoint;
        this.httpMethod = httpMethod;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public Long getVersionId() {
        return versionId;
    }

    public Api getApi() {
        return api;
    }

    public String getVersion() {
        return version;
    }

    public String getReleaseNotes() {
        return releaseNotes;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public String getBaseUrl() {
        return baseUrl;
    }

    public String getEndpoint() {
        return endpoint;
    }

    public String getHttpMethod() {
        return httpMethod;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }
}
