package com.apiforge.repository;

import com.apiforge.entity.ApiKey;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ApiKeyRepository extends JpaRepository<ApiKey, Long> {

    @EntityGraph(attributePaths = {"owner", "owner.roles"})
    Optional<ApiKey> findByKeyId(String keyId);

    List<ApiKey> findAllByOwner_UserIdOrderByCreatedAtDesc(Long ownerId);

    Optional<ApiKey> findByApiKeyIdAndOwner_UserId(Long apiKeyId, Long ownerId);
}
