package com.apiforge.repository;

import com.apiforge.entity.ApiKey;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface ApiKeyRepository extends JpaRepository<ApiKey, Long> {

    @EntityGraph(attributePaths = {"owner", "owner.roles", "rateLimitPolicy"})
    Optional<ApiKey> findByKeyId(String keyId);

    @EntityGraph(attributePaths = "owner")
    @Query("select k from ApiKey k where k.owner.userId = :ownerId order by k.createdAt desc")
    List<ApiKey> findAllByOwnerIdOrderByCreatedAtDesc(@Param("ownerId") Long ownerId);
}
