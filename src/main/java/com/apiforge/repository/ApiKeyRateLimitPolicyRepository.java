package com.apiforge.repository;

import com.apiforge.entity.ApiKeyRateLimitPolicy;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.jpa.repository.Lock;

import java.util.Optional;

public interface ApiKeyRateLimitPolicyRepository
        extends JpaRepository<ApiKeyRateLimitPolicy, Long> {

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select p from ApiKeyRateLimitPolicy p where p.apiKey.apiKeyId = :apiKeyId")
    Optional<ApiKeyRateLimitPolicy> findByApiKeyIdForUpdate(@Param("apiKeyId") Long apiKeyId);

    @Query("select p from ApiKeyRateLimitPolicy p where p.apiKey.apiKeyId = :apiKeyId")
    Optional<ApiKeyRateLimitPolicy> findByApiKeyId(@Param("apiKeyId") Long apiKeyId);

    @Modifying
    @Transactional
    @Query(value = """
            INSERT IGNORE INTO api_key_rate_limit_policies
                (api_key_id, enabled, request_limit, window_seconds, policy_version, requests_used,
                 window_start, updated_at)
            SELECT k.api_key_id, TRUE, :requestLimit, :windowSeconds, 0, 0,
                   CURRENT_TIMESTAMP(6), CURRENT_TIMESTAMP(6)
            FROM api_keys k
            LEFT JOIN api_key_rate_limit_policies p ON p.api_key_id = k.api_key_id
            WHERE p.api_key_id IS NULL
            """, nativeQuery = true)
    int insertMissingPolicies(
            @Param("requestLimit") int requestLimit,
            @Param("windowSeconds") int windowSeconds);
}
