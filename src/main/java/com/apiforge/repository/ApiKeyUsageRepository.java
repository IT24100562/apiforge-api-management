package com.apiforge.repository;

import com.apiforge.entity.ApiKeyUsage;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;

public interface ApiKeyUsageRepository extends JpaRepository<ApiKeyUsage, Long> {

    Page<ApiKeyUsage> findAllByApiKey_ApiKeyIdAndApiKey_Owner_UserId(
            Long apiKeyId, Long ownerId, Pageable pageable);

    Page<ApiKeyUsage> findAllByApiKey_ApiKeyIdAndApiKey_Owner_UserIdAndCreatedAtGreaterThanEqualAndCreatedAtLessThan(
            Long apiKeyId, Long ownerId, Instant from, Instant to, Pageable pageable);

    @Query("""
            SELECT COUNT(u) AS requestCount,
                   COALESCE(SUM(CASE WHEN u.statusCode < 400 THEN 1 ELSE 0 END), 0)
                       AS successfulRequests,
                   COALESCE(SUM(CASE WHEN u.statusCode >= 400 AND u.statusCode < 500
                                     THEN 1 ELSE 0 END), 0) AS clientErrorRequests,
                   COALESCE(SUM(CASE WHEN u.statusCode >= 500 THEN 1 ELSE 0 END), 0)
                       AS serverErrorRequests,
                   COALESCE(AVG(u.durationMs), 0) AS averageDurationMs
            FROM ApiKeyUsage u
            WHERE u.apiKey.apiKeyId = :apiKeyId
              AND u.apiKey.owner.userId = :ownerId
              AND u.createdAt >= :from
              AND u.createdAt < :to
            """)
    SummaryProjection summarize(
            @Param("apiKeyId") Long apiKeyId,
            @Param("ownerId") Long ownerId,
            @Param("from") Instant from,
            @Param("to") Instant to);

    interface SummaryProjection {
        Long getRequestCount();

        Long getSuccessfulRequests();

        Long getClientErrorRequests();

        Long getServerErrorRequests();

        Double getAverageDurationMs();
    }
}
