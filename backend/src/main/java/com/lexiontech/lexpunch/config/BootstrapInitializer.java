package com.lexiontech.lexpunch.config;

import com.lexiontech.lexpunch.domain.*;
import com.lexiontech.lexpunch.repository.*;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
public class BootstrapInitializer implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(BootstrapInitializer.class);

    private final AppProperties properties;
    private final UserRepository userRepository;
    private final RoleRepository roleRepository;
    private final UserRoleRepository userRoleRepository;
    private final PasswordEncoder passwordEncoder;

    public BootstrapInitializer(
        AppProperties properties,
        UserRepository userRepository,
        RoleRepository roleRepository,
        UserRoleRepository userRoleRepository,
        PasswordEncoder passwordEncoder
    ) {
        this.properties = properties;
        this.userRepository = userRepository;
        this.roleRepository = roleRepository;
        this.userRoleRepository = userRoleRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(String... args) {
        String email = properties.bootstrap().superAdminEmail();
        String password = properties.bootstrap().superAdminPassword();
        if (email == null || email.isBlank() || password == null || password.isBlank()) {
            return;
        }
        String normalizedEmail = email.trim().toLowerCase();
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            return;
        }
        RoleEntity superRole = roleRepository.findByName("SUPER_ADMIN")
            .orElseThrow(() -> new IllegalStateException("SUPER_ADMIN role not seeded"));

        UserEntity admin = new UserEntity();
        admin.setEmail(normalizedEmail);
        admin.setPasswordHash(passwordEncoder.encode(password));
        admin.setFullName("LexPunch Platform Administrator");
        admin.setStatus("ACTIVE");
        admin.setPlatformAdmin(true);
        admin = userRepository.save(admin);

        UserRoleEntity ur = new UserRoleEntity();
        ur.setUserId(admin.getId());
        ur.setRoleId(superRole.getId());
        userRoleRepository.save(ur);

        log.info("Bootstrapped SUPER_ADMIN account from environment configuration: {}", normalizedEmail);
    }
}
