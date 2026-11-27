package com.apiforge.service;

import com.apiforge.dto.UserCreateRequest;
import com.apiforge.dto.UserResponse;
import com.apiforge.dto.UserUpdateRequest;
import com.apiforge.entity.ApiUser;
import com.apiforge.entity.Role;
import com.apiforge.exception.ConflictException;
import com.apiforge.exception.InvalidRequestException;
import com.apiforge.exception.ResourceNotFoundException;
import com.apiforge.repository.ApiUserRepository;
import com.apiforge.repository.RoleRepository;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@Transactional
public class UserService {

    private static final String ADMIN_ROLE = "ADMIN";

    private final ApiUserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final AuditLogService auditLogService;

    public UserService(ApiUserRepository userRepository,
                      RoleRepository roleRepository,
                      PasswordEncoder passwordEncoder,
                      AuditLogService auditLogService) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.auditLogService = auditLogService;
    }

    @Transactional(readOnly = true)
    public Page<UserResponse> findAll(Pageable pageable) {
        Page<ApiUser> users = userRepository.findAll(pageable);
        if (users.isEmpty()) {
            return users.map(UserService::toResponse);
        }

        List<Long> userIds = users.getContent().stream()
                .map(ApiUser::getUserId)
                .toList();
        Map<Long, ApiUser> usersWithRoles = userRepository.findDistinctByUserIdIn(userIds).stream()
                .collect(Collectors.toMap(ApiUser::getUserId, user -> user));
        return users.map(user -> toResponse(usersWithRoles.get(user.getUserId())));
    }

    @Transactional(readOnly = true)
    public UserResponse findById(Long userId) {
        return toResponse(findEntityById(userId));
    }

    public UserResponse create(UserCreateRequest request) {
        String email = normalizeEmail(request.email());
        if (userRepository.existsByEmailIgnoreCase(email)) {
            throw new ConflictException("A user with this email already exists");
        }
        validateBcryptPasswordLength(request.password());

        ApiUser user = new ApiUser();
        user.setFullName(request.fullName().trim());
        user.setEmail(email);
        user.setPasswordHash(passwordEncoder.encode(request.password()));
        Set<String> roleNames = request.roleNames() == null || request.roleNames().isEmpty()
                ? Set.of("DEVELOPER")
                : request.roleNames();
        user.setRoles(resolveRoles(roleNames));
        ApiUser saved = userRepository.save(user);
        auditLogService.record("CREATE", "USER", saved.getUserId());
        return toResponse(saved);
    }

    public UserResponse update(Long userId, UserUpdateRequest request) {
        ApiUser user = findEntityById(userId);
        String email = normalizeEmail(request.email());
        userRepository.findByEmailIgnoreCase(email)
                .filter(existing -> !existing.getUserId().equals(userId))
                .ifPresent(existing -> {
                    throw new ConflictException("A user with this email already exists");
                });

        Set<Role> updatedRoles = resolveRoles(request.roleNames());
        boolean retainsAdmin = updatedRoles.stream().anyMatch(role -> ADMIN_ROLE.equals(role.getName()));
        if (wouldRemoveLastEnabledAdmin(user, request.enabled(), retainsAdmin)) {
            throw new ConflictException("At least one enabled administrator must remain");
        }

        user.setFullName(request.fullName().trim());
        user.setEmail(email);
        user.setEnabled(request.enabled());
        user.setRoles(updatedRoles);
        if (request.password() != null) {
            validateBcryptPasswordLength(request.password());
            user.setPasswordHash(passwordEncoder.encode(request.password()));
        }
        ApiUser saved = userRepository.save(user);
        auditLogService.record("UPDATE", "USER", saved.getUserId());
        return toResponse(saved);
    }

    public void deactivate(Long userId) {
        ApiUser user = findEntityById(userId);
        if (wouldRemoveLastEnabledAdmin(user, false, false)) {
            throw new ConflictException("At least one enabled administrator must remain");
        }
        user.setEnabled(false);
        auditLogService.record("DEACTIVATE", "USER", userId);
    }

    private boolean wouldRemoveLastEnabledAdmin(ApiUser user, boolean remainsEnabled,
                                                 boolean retainsAdminRole) {
        boolean isCurrentlyEnabledAdmin = user.isEnabled()
                && user.getRoles().stream().anyMatch(role -> ADMIN_ROLE.equals(role.getName()));
        boolean willRemainEnabledAdmin = remainsEnabled && retainsAdminRole;
        return isCurrentlyEnabledAdmin && !willRemainEnabledAdmin
                && userRepository.countByEnabledTrueAndRoles_Name(ADMIN_ROLE) <= 1;
    }

    private Set<Role> resolveRoles(Set<String> names) {
        return names.stream()
                .map(name -> roleRepository.findByName(name.toUpperCase(Locale.ROOT))
                        .orElseThrow(() -> new ConflictException("Unknown role: " + name)))
                .collect(Collectors.toSet());
    }

    private ApiUser findEntityById(Long userId) {
        return userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found: " + userId));
    }

    private static String normalizeEmail(String email) {
        return email.trim().toLowerCase(Locale.ROOT);
    }

    private static void validateBcryptPasswordLength(String password) {
        if (password.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new InvalidRequestException("Password exceeds the maximum supported encoded length");
        }
    }

    private static UserResponse toResponse(ApiUser user) {
        Set<String> roles = user.getRoles().stream()
                .map(Role::getName)
                .collect(Collectors.toUnmodifiableSet());
        return new UserResponse(
                user.getUserId(),
                user.getFullName(),
                user.getEmail(),
                user.isEnabled(),
                roles,
                user.getCreatedAt(),
                user.getUpdatedAt());
    }
}
