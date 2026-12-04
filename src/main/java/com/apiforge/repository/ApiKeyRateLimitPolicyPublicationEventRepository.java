package com.apiforge.repository;

import com.apiforge.entity.ApiKeyRateLimitPolicyPublicationEvent;
import com.apiforge.entity.ApiKeyRateLimitPolicyPublicationEvent.Status;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface ApiKeyRateLimitPolicyPublicationEventRepository
        extends JpaRepository<ApiKeyRateLimitPolicyPublicationEvent, Long> {

    Optional<ApiKeyRateLimitPolicyPublicationEvent>
            findByAggregateTypeAndAggregateIdAndPolicyVersion(
                    String aggregateType, Long aggregateId, long policyVersion);

    @Modifying
    @Query(value = """
            INSERT INTO api_key_rate_limit_policy_outbox
                (aggregate_type, aggregate_id, policy_version, snapshot_payload, payload_hash,
                 status, attempt_count, created_at, updated_at, next_attempt_at)
            SELECT
                'API_KEY_RATE_LIMIT_POLICY',
                api_key.api_key_id,
                policy.policy_version,
                CONCAT(
                    '{"aggregateType":"API_KEY_RATE_LIMIT_POLICY","aggregateId":',
                    api_key.api_key_id,
                    ',"ownerId":', api_key.owner_id,
                    ',"policyVersion":', policy.policy_version,
                    ',"enabled":', IF(policy.enabled, 'true', 'false'),
                    ',"requestLimit":', policy.request_limit,
                    ',"windowSeconds":', policy.window_seconds,
                    '}'),
                SHA2(CONCAT(
                    '{"aggregateType":"API_KEY_RATE_LIMIT_POLICY","aggregateId":',
                    api_key.api_key_id,
                    ',"ownerId":', api_key.owner_id,
                    ',"policyVersion":', policy.policy_version,
                    ',"enabled":', IF(policy.enabled, 'true', 'false'),
                    ',"requestLimit":', policy.request_limit,
                    ',"windowSeconds":', policy.window_seconds,
                    '}'), 256),
                'PENDING',
                0,
                UTC_TIMESTAMP(6),
                UTC_TIMESTAMP(6),
                UTC_TIMESTAMP(6)
            FROM api_key_rate_limit_policies policy
            JOIN api_keys api_key ON api_key.api_key_id = policy.api_key_id
            LEFT JOIN api_key_rate_limit_policy_outbox event
                ON event.aggregate_type = 'API_KEY_RATE_LIMIT_POLICY'
                AND event.aggregate_id = api_key.api_key_id
                AND event.policy_version = policy.policy_version
            WHERE event.event_id IS NULL
            ON DUPLICATE KEY UPDATE
                aggregate_id = api_key_rate_limit_policy_outbox.aggregate_id
            """, nativeQuery = true)
    int enqueueMissingPolicySnapshots();

    @Modifying
    @Query(value = """
            INSERT INTO api_key_rate_limit_policy_outbox
                (aggregate_type, aggregate_id, policy_version, snapshot_payload, payload_hash,
                 status, attempt_count, created_at, updated_at, next_attempt_at)
            SELECT
                'API_SUBSCRIPTION_QUOTA_POLICY',
                subscription.subscription_id,
                subscription.quota_policy_version,
                CONCAT(
                    '{"aggregateType":"API_SUBSCRIPTION_QUOTA_POLICY","aggregateId":',
                    subscription.subscription_id,
                    ',"subscriptionId":', subscription.subscription_id,
                    ',"ownerId":', subscription.developer_id,
                    ',"apiId":', subscription.api_id,
                    ',"policyVersion":', subscription.quota_policy_version,
                    ',"active":true,"dailyRequestLimit":', plan.daily_request_limit,
                    '}'),
                SHA2(CONCAT(
                    '{"aggregateType":"API_SUBSCRIPTION_QUOTA_POLICY","aggregateId":',
                    subscription.subscription_id,
                    ',"subscriptionId":', subscription.subscription_id,
                    ',"ownerId":', subscription.developer_id,
                    ',"apiId":', subscription.api_id,
                    ',"policyVersion":', subscription.quota_policy_version,
                    ',"active":true,"dailyRequestLimit":', plan.daily_request_limit,
                    '}'), 256),
                'PENDING',
                0,
                UTC_TIMESTAMP(6),
                UTC_TIMESTAMP(6),
                UTC_TIMESTAMP(6)
            FROM api_subscriptions subscription
            JOIN api_plans plan ON plan.plan_id = subscription.plan_id
            LEFT JOIN api_key_rate_limit_policy_outbox event
                ON event.aggregate_type = 'API_SUBSCRIPTION_QUOTA_POLICY'
                AND event.aggregate_id = subscription.subscription_id
                AND event.policy_version = subscription.quota_policy_version
            WHERE subscription.status = 'APPROVED'
              AND plan.daily_request_limit > 0
              AND event.event_id IS NULL
            ON DUPLICATE KEY UPDATE
                aggregate_id = api_key_rate_limit_policy_outbox.aggregate_id
            """, nativeQuery = true)
    int enqueueMissingSubscriptionQuotaSnapshots();

    @Modifying
    @Query(value = """
            UPDATE api_key_rate_limit_policy_outbox event
            JOIN api_key_rate_limit_policies policy
              ON event.aggregate_type = 'API_KEY_RATE_LIMIT_POLICY'
             AND event.aggregate_id = policy.api_key_id
             AND event.policy_version = policy.policy_version
            SET event.status = 'PENDING',
                event.attempt_count = 0,
                event.updated_at = UTC_TIMESTAMP(6),
                event.next_attempt_at = UTC_TIMESTAMP(6),
                event.last_attempt_at = NULL,
                event.published_at = NULL,
                event.last_error_code = NULL,
                event.lease_until = NULL,
                event.claim_token = NULL,
                event.row_version = event.row_version + 1
            """, nativeQuery = true)
    int republishCurrentApiKeySnapshots();

    @Modifying
    @Query(value = """
            UPDATE api_key_rate_limit_policy_outbox event
            JOIN api_subscriptions subscription
              ON event.aggregate_type = 'API_SUBSCRIPTION_QUOTA_POLICY'
             AND event.aggregate_id = subscription.subscription_id
             AND event.policy_version = subscription.quota_policy_version
            JOIN api_plans plan ON plan.plan_id = subscription.plan_id
            SET event.status = 'PENDING',
                event.attempt_count = 0,
                event.updated_at = UTC_TIMESTAMP(6),
                event.next_attempt_at = UTC_TIMESTAMP(6),
                event.last_attempt_at = NULL,
                event.published_at = NULL,
                event.last_error_code = NULL,
                event.lease_until = NULL,
                event.claim_token = NULL,
                event.row_version = event.row_version + 1
            WHERE subscription.status = 'APPROVED'
              AND plan.daily_request_limit > 0
            """, nativeQuery = true)
    int republishCurrentSubscriptionQuotaSnapshots();

    @Query(value = """
            SELECT COUNT(*) FROM (
                SELECT policy.api_key_id
                FROM api_key_rate_limit_policies policy
                LEFT JOIN api_key_rate_limit_policy_outbox event
                  ON event.aggregate_type = 'API_KEY_RATE_LIMIT_POLICY'
                 AND event.aggregate_id = policy.api_key_id
                 AND event.policy_version = policy.policy_version
                WHERE event.event_id IS NULL OR event.status <> 'PUBLISHED'
                UNION ALL
                SELECT subscription.subscription_id
                FROM api_subscriptions subscription
                JOIN api_plans plan ON plan.plan_id = subscription.plan_id
                LEFT JOIN api_key_rate_limit_policy_outbox event
                  ON event.aggregate_type = 'API_SUBSCRIPTION_QUOTA_POLICY'
                 AND event.aggregate_id = subscription.subscription_id
                 AND event.policy_version = subscription.quota_policy_version
                WHERE subscription.status = 'APPROVED'
                  AND plan.daily_request_limit > 0
                  AND (event.event_id IS NULL OR event.status <> 'PUBLISHED')
            ) required_snapshots
            """, nativeQuery = true)
    long countUnpublishedCurrentSnapshots();

    @Query("""
            select event from ApiKeyRateLimitPolicyPublicationEvent event
            where event.status = :status
              and event.nextAttemptAt <= :now
            order by event.nextAttemptAt asc, event.eventId asc
            """)
    List<ApiKeyRateLimitPolicyPublicationEvent> findDuePending(
            @Param("status") Status status,
            @Param("now") Instant now,
            Pageable pageable);

    @Query("""
            select event from ApiKeyRateLimitPolicyPublicationEvent event
            where event.status = :status
              and event.leaseUntil <= :now
            order by event.leaseUntil asc, event.eventId asc
            """)
    List<ApiKeyRateLimitPolicyPublicationEvent> findExpiredClaims(
            @Param("status") Status status,
            @Param("now") Instant now,
            Pageable pageable);
}
