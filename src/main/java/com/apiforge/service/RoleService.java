package com.apiforge.service;

import com.apiforge.dto.RoleRequest;
import com.apiforge.dto.RoleResponse;
import com.apiforge.entity.Role;
import com.apiforge.exception.ConflictException;
import com.apiforge.exception.ResourceNotFoundException;
import com.apiforge.repository.ApiUserRepository;
import com.apiforge.repository.RoleRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Locale;

@Service
@Transactional
public class RoleService {

    private final RoleRepository roleRepository;
    private final ApiUserRepository userRepository;
    private final AuditLogService auditLogService;

    public RoleService(RoleRepository roleRepository, ApiUserRepository userRepository,
                       AuditLogService auditLogService) {
        this.roleRepository = roleRepository;
        this.userRepository = userRepository;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public List<RoleResponse> findAll() {
        return roleRepository.findAll().stream().map(RoleService::toResponse).toList();
    }

    public RoleResponse create(RoleRequest request) {
        String name = request.name().toUpperCase(Locale.ROOT);
        if (roleRepository.existsByName(name)) {
            throw new ConflictException("Role already exists: " + name);
        }
        Role saved = roleRepository.save(new Role(name));
        auditLogService.record("CREATE", "ROLE", saved.getRoleId());
        return toResponse(saved);
    }

    public RoleResponse update(Long roleId, RoleRequest request) {
        Role role = findEntityById(roleId);
        String name = request.name().toUpperCase(Locale.ROOT);
        roleRepository.findByName(name)
                .filter(existing -> !existing.getRoleId().equals(roleId))
                .ifPresent(existing -> {
                    throw new ConflictException("Role already exists: " + name);
                });
        if (("ADMIN".equals(role.getName()) || "DEVELOPER".equals(role.getName()))
                && !role.getName().equals(name)) {
            throw new ConflictException("Built-in roles cannot be renamed");
        }
        if (!role.getName().equals(name) && userRepository.existsByRoles_RoleId(roleId)) {
            throw new ConflictException("A role assigned to users cannot be renamed");
        }
        role.setName(name);
        Role saved = roleRepository.save(role);
        auditLogService.record("UPDATE", "ROLE", saved.getRoleId());
        return toResponse(saved);
    }

    public void delete(Long roleId) {
        Role role = findEntityById(roleId);
        if ("ADMIN".equals(role.getName()) || "DEVELOPER".equals(role.getName())) {
            throw new ConflictException("Built-in roles cannot be deleted");
        }
        if (userRepository.existsByRoles_RoleId(roleId)) {
            throw new ConflictException("A role assigned to users cannot be deleted");
        }
        roleRepository.delete(role);
        auditLogService.record("DELETE", "ROLE", roleId);
    }

    private Role findEntityById(Long roleId) {
        return roleRepository.findById(roleId)
                .orElseThrow(() -> new ResourceNotFoundException("Role not found: " + roleId));
    }

    private static RoleResponse toResponse(Role role) {
        return new RoleResponse(role.getRoleId(), role.getName());
    }
}
