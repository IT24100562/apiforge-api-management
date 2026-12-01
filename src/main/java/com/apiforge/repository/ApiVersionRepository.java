package com.apiforge.repository;

import com.apiforge.entity.ApiVersion;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface ApiVersionRepository extends JpaRepository<ApiVersion, Long> {

    Page<ApiVersion> findAllByApi_ApiId(Long apiId, Pageable pageable);

    Optional<ApiVersion> findByVersionIdAndApi_ApiId(Long versionId, Long apiId);

    boolean existsByApi_ApiId(Long apiId);

    boolean existsByApi_ApiIdAndVersion(Long apiId, String version);
}
