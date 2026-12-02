package com.apiforge.repository;

import com.apiforge.entity.Api;
import com.apiforge.entity.ApiSubscriptionStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import jakarta.persistence.LockModeType;
import java.util.Optional;

public interface ApiRepository extends JpaRepository<Api, Long> {

    long countByStatusIgnoreCase(String status);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select api from Api api where api.apiId = :apiId")
    Optional<Api> findByIdForUpdate(@Param("apiId") Long apiId);

    @Query("""
            select api from Api api
            where (:search is null
                or lower(api.name) like lower(concat('%', :search, '%'))
                or lower(coalesce(api.description, '')) like lower(concat('%', :search, '%')))
              and (:httpMethod is null or upper(api.httpMethod) = :httpMethod)
              and (:status is null or upper(api.status) = :status)
            """)
    Page<Api> searchApis(
            @Param("search") String search,
            @Param("httpMethod") String httpMethod,
            @Param("status") String status,
            Pageable pageable);

    @Query("""
            select api from Api api
            where (:search is null
                or lower(api.name) like lower(concat('%', :search, '%'))
                or lower(coalesce(api.description, '')) like lower(concat('%', :search, '%')))
              and (:httpMethod is null or upper(api.httpMethod) = :httpMethod)
              and (:status is null or upper(api.status) = :status)
              and exists (
                  select subscription.subscriptionId from ApiSubscription subscription
                  where subscription.api = api
                    and subscription.developer.userId = :developerId
                    and subscription.status = :subscriptionStatus)
            """)
    Page<Api> searchSubscribedApis(
            @Param("search") String search,
            @Param("httpMethod") String httpMethod,
            @Param("status") String status,
            @Param("developerId") Long developerId,
            @Param("subscriptionStatus") ApiSubscriptionStatus subscriptionStatus,
            Pageable pageable);
}
