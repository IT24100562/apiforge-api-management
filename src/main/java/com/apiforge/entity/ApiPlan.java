package com.apiforge.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.PrePersist;
import jakarta.persistence.PreUpdate;
import jakarta.persistence.Table;
import jakarta.persistence.UniqueConstraint;

import java.time.LocalDateTime;

@Entity
@Table(
        name = "api_plans",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_api_plans_code",
                columnNames = "code"))
public class ApiPlan {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "plan_id")
    private Long id;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20, updatable = false)
    private ApiPlanCode code;

    @Column(nullable = false, length = 100)
    private String name;

    @Column(length = 500)
    private String description;

    @Column(name = "daily_request_limit", nullable = false)
    private long dailyRequestLimit;

    @Column(nullable = false)
    private boolean active = true;

    @Column(
            name = "policy_version",
            nullable = false,
            columnDefinition = "BIGINT NOT NULL DEFAULT 1")
    private long policyVersion = 1;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt;

    protected ApiPlan() {
    }

    public ApiPlan(
            ApiPlanCode code,
            String name,
            String description,
            long dailyRequestLimit) {
        this.code = code;
        this.name = name;
        this.description = description;
        this.dailyRequestLimit = dailyRequestLimit;
    }

    @PrePersist
    protected void onCreate() {
        LocalDateTime now = LocalDateTime.now();
        createdAt = now;
        updatedAt = now;
    }

    @PreUpdate
    protected void onUpdate() {
        updatedAt = LocalDateTime.now();
    }

    public void updateDetails(String name, String description, long dailyRequestLimit) {
        if (this.dailyRequestLimit != dailyRequestLimit) {
            policyVersion++;
        }
        this.name = name;
        this.description = description;
        this.dailyRequestLimit = dailyRequestLimit;
    }

    public boolean setActive(boolean active) {
        if (this.active == active) {
            return false;
        }
        this.active = active;
        return true;
    }

    public Long getId() {
        return id;
    }

    public ApiPlanCode getCode() {
        return code;
    }

    public String getName() {
        return name;
    }

    public String getDescription() {
        return description;
    }

    public long getDailyRequestLimit() {
        return dailyRequestLimit;
    }

    public boolean isActive() {
        return active;
    }

    public long getPolicyVersion() {
        return policyVersion;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getUpdatedAt() {
        return updatedAt;
    }
}
