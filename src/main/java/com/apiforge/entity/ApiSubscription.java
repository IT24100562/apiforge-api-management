package com.apiforge.entity;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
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
        name = "api_subscriptions",
        uniqueConstraints = @UniqueConstraint(
                name = "uk_api_subscriptions_developer_api",
                columnNames = {"developer_id", "api_id"}),
        indexes = {
                @Index(
                        name = "idx_api_subscriptions_developer_created",
                        columnList = "developer_id, created_at"),
                @Index(
                        name = "idx_api_subscriptions_status_created",
                        columnList = "status, created_at"),
                @Index(
                        name = "idx_api_subscriptions_status_plan",
                        columnList = "status, plan_id")
        })
public class ApiSubscription {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "subscription_id")
    private Long subscriptionId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "developer_id",
            nullable = false,
            updatable = false,
            foreignKey = @ForeignKey(name = "fk_api_subscriptions_developer"))
    private ApiUser developer;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(
            name = "api_id",
            nullable = false,
            updatable = false,
            foreignKey = @ForeignKey(name = "fk_api_subscriptions_api"))
    private Api api;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "plan_id",
            foreignKey = @ForeignKey(name = "fk_api_subscriptions_plan"))
    private ApiPlan plan;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ApiSubscriptionStatus status = ApiSubscriptionStatus.PENDING;

    @Column(
            name = "quota_policy_version",
            nullable = false,
            columnDefinition = "BIGINT NOT NULL DEFAULT 0")
    private long quotaPolicyVersion;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @Column(name = "reviewed_at")
    private LocalDateTime reviewedAt;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(
            name = "reviewed_by",
            foreignKey = @ForeignKey(name = "fk_api_subscriptions_reviewer"))
    private ApiUser reviewedBy;

    @Column(name = "rejection_reason", length = 500)
    private String rejectionReason;

    protected ApiSubscription() {
    }

    public ApiSubscription(ApiUser developer, Api api) {
        this.developer = developer;
        this.api = api;
    }

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public void cancel() {
        status = ApiSubscriptionStatus.CANCELLED;
    }

    public void assignPlan(ApiPlan plan) {
        this.plan = plan;
    }

    public long advanceQuotaPolicyVersion() {
        quotaPolicyVersion = Math.incrementExact(quotaPolicyVersion);
        return quotaPolicyVersion;
    }

    public void review(
            ApiSubscriptionStatus newStatus,
            ApiUser reviewer,
            LocalDateTime reviewTime,
            String reason) {
        status = newStatus;
        reviewedBy = reviewer;
        reviewedAt = reviewTime;
        rejectionReason = reason;
    }

    public Long getSubscriptionId() {
        return subscriptionId;
    }

    public ApiUser getDeveloper() {
        return developer;
    }

    public Api getApi() {
        return api;
    }

    public ApiPlan getPlan() {
        return plan;
    }

    public ApiSubscriptionStatus getStatus() {
        return status;
    }

    public long getQuotaPolicyVersion() {
        return quotaPolicyVersion;
    }

    public LocalDateTime getCreatedAt() {
        return createdAt;
    }

    public LocalDateTime getReviewedAt() {
        return reviewedAt;
    }

    public ApiUser getReviewedBy() {
        return reviewedBy;
    }

    public String getRejectionReason() {
        return rejectionReason;
    }
}
