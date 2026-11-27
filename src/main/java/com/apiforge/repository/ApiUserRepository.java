package com.apiforge.repository;

import com.apiforge.entity.ApiUser;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface ApiUserRepository extends JpaRepository<ApiUser, Long> {

    @EntityGraph(attributePaths = "roles")
    List<ApiUser> findDistinctByUserIdIn(Collection<Long> userIds);

    Optional<ApiUser> findByEmailIgnoreCase(String email);

    boolean existsByEmailIgnoreCase(String email);

    boolean existsByEnabledTrueAndRoles_Name(String roleName);

    boolean existsByRoles_RoleId(Long roleId);

    long countByEnabledTrueAndRoles_Name(String roleName);

    long countByEnabledTrue();
}
