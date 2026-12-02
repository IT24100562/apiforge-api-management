package com.apiforge.repository;

import com.apiforge.entity.ApiPlan;
import com.apiforge.entity.ApiPlanCode;
import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ApiPlanRepository extends JpaRepository<ApiPlan, Long> {

    boolean existsByCode(ApiPlanCode code);

    List<ApiPlan> findAllByOrderByIdAsc();

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select plan from ApiPlan plan where plan.id = :planId")
    Optional<ApiPlan> findByIdForUpdate(@Param("planId") Long planId);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select plan from ApiPlan plan where plan.code = :code")
    Optional<ApiPlan> findByCodeForUpdate(@Param("code") ApiPlanCode code);
}
