package com.apiforge.repository;

import com.apiforge.entity.ApiSubscription;
import com.apiforge.entity.ApiSubscriptionStatus;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ApiSubscriptionRepository extends JpaRepository<ApiSubscription, Long> {

    boolean existsByDeveloper_UserIdAndApi_ApiId(Long developerId, Long apiId);

    boolean existsByDeveloper_UserIdAndApi_ApiIdAndStatus(
            Long developerId, Long apiId, ApiSubscriptionStatus status);

    boolean existsByApi_ApiId(Long apiId);

    @EntityGraph(attributePaths = {"developer", "api", "reviewedBy", "plan"})
    @Query(
            value = """
                    select subscription from ApiSubscription subscription
                    where (:developerId is null or subscription.developer.userId = :developerId)
                      and (:status is null or subscription.status = :status)
                    """,
            countQuery = """
                    select count(subscription) from ApiSubscription subscription
                    where (:developerId is null or subscription.developer.userId = :developerId)
                      and (:status is null or subscription.status = :status)
                    """)
    Page<ApiSubscription> searchSubscriptions(
            @Param("developerId") Long developerId,
            @Param("status") ApiSubscriptionStatus status,
            Pageable pageable);

    @EntityGraph(attributePaths = {"developer", "api", "reviewedBy", "plan"})
    Optional<ApiSubscription> findWithRelationshipsBySubscriptionId(Long subscriptionId);

    @EntityGraph(attributePaths = "plan")
    Optional<ApiSubscription> findWithPlanByDeveloper_UserIdAndApi_ApiIdAndStatus(
            Long developerId, Long apiId, ApiSubscriptionStatus status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select subscription from ApiSubscription subscription "
            + "where subscription.subscriptionId = :subscriptionId")
    Optional<ApiSubscription> findByIdForUpdate(@Param("subscriptionId") Long subscriptionId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select subscription from ApiSubscription subscription "
            + "where subscription.status = :status and subscription.plan is null "
            + "order by subscription.subscriptionId")
    List<ApiSubscription> findApprovedWithoutPlanForUpdate(
            @Param("status") ApiSubscriptionStatus status,
            Pageable pageable);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select subscription from ApiSubscription subscription "
            + "where subscription.status = :status and subscription.plan.id = :planId "
            + "order by subscription.subscriptionId")
    List<ApiSubscription> findApprovedByPlanIdForUpdate(
            @Param("status") ApiSubscriptionStatus status,
            @Param("planId") Long planId);
}
