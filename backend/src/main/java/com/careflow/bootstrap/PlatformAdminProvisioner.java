package com.careflow.bootstrap;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.careflow.user.Roles;
import com.careflow.user.User;
import com.careflow.user.UserRepository;

import java.util.Optional;

@Component
public class PlatformAdminProvisioner implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(PlatformAdminProvisioner.class);

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${PLATFORM_ADMIN_USERNAME:}")
    private String adminUsername;

    @Value("${PLATFORM_ADMIN_PASSWORD:}")
    private String adminPassword;

    @Value("${PLATFORM_ADMIN_FULL_NAME:Platform Administrator}")
    private String adminFullName;

    public PlatformAdminProvisioner(UserRepository userRepository, PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (adminUsername == null || adminUsername.isBlank()
                || adminPassword == null || adminPassword.isBlank()) {
            log.debug("Platform administrator provisioning skipped: PLATFORM_ADMIN_USERNAME or PLATFORM_ADMIN_PASSWORD not set.");
            return;
        }

        String trimmedUsername = adminUsername.trim();

        Optional<User> existingUserOpt = userRepository.findByUsername(trimmedUsername);
        if (existingUserOpt.isPresent()) {
            User existingUser = existingUserOpt.get();
            if (existingUser.getRole() == Roles.PLATFORM_ADMIN) {
                log.info("Platform administrator account '{}' already exists. Skipping provisioning without modifying credentials.", trimmedUsername);
            } else {
                log.warn("Configured platform administrator username '{}' already belongs to a user with role '{}'. Skipping provisioning to avoid privilege conflict or account overwrite.", trimmedUsername, existingUser.getRole());
            }
            return;
        }

        User admin = new User();
        admin.setUsername(trimmedUsername);
        admin.setPasswordHash(passwordEncoder.encode(adminPassword));
        admin.setFullName(adminFullName != null && !adminFullName.isBlank() ? adminFullName.trim() : "Platform Administrator");
        admin.setRole(Roles.PLATFORM_ADMIN);
        admin.setClinic(null);
        admin.setActive(true);

        userRepository.save(admin);
        log.info("Platform administrator account '{}' provisioned successfully.", trimmedUsername);
    }
}
