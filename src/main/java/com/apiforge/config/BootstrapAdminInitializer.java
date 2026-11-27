package com.apiforge.config;

import com.apiforge.entity.ApiUser;
import com.apiforge.entity.Role;
import com.apiforge.repository.ApiUserRepository;
import com.apiforge.repository.RoleRepository;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Set;

@Component
public class BootstrapAdminInitializer implements ApplicationRunner {

    private final ApiUserRepository userRepository;
    private final RoleRepository roleRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminName;
    private final String adminEmail;
    private final String adminPassword;

    public BootstrapAdminInitializer(
            ApiUserRepository userRepository,
            RoleRepository roleRepository,
            PasswordEncoder passwordEncoder,
            @Value("${apiforge.bootstrap-admin.name:}") String adminName,
            @Value("${apiforge.bootstrap-admin.email:}") String adminEmail,
            @Value("${apiforge.bootstrap-admin.password:}") String adminPassword) {
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminName = adminName;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        Role adminRole = roleRepository.findByName("ADMIN")
                .orElseGet(() -> roleRepository.save(new Role("ADMIN")));
        roleRepository.findByName("DEVELOPER")
                .orElseGet(() -> roleRepository.save(new Role("DEVELOPER")));

        if (userRepository.existsByEnabledTrueAndRoles_Name("ADMIN")) {
            return;
        }
        if (adminName.isBlank() || adminEmail.isBlank() || adminPassword.isBlank()) {
            throw new IllegalStateException(
                    "No enabled ADMIN exists. Configure the APIFORGE_BOOTSTRAP_ADMIN_* variables.");
        }
        if (adminPassword.length() < 12
                || adminPassword.getBytes(StandardCharsets.UTF_8).length > 72) {
            throw new IllegalStateException(
                    "Bootstrap admin password must be at least 12 characters and no more than 72 UTF-8 bytes.");
        }

        String normalizedEmail = adminEmail.trim().toLowerCase(Locale.ROOT);
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new IllegalStateException(
                    "Bootstrap admin email already belongs to an account, but no enabled ADMIN exists.");
        }

        ApiUser admin = new ApiUser();
        admin.setFullName(adminName.trim());
        admin.setEmail(normalizedEmail);
        admin.setPasswordHash(passwordEncoder.encode(adminPassword));
        admin.setEnabled(true);
        admin.setRoles(Set.of(adminRole));
        userRepository.save(admin);
    }
}
