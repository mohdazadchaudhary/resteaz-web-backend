package com.restaurant.backend.Config;

import com.restaurant.backend.entity.AppUser;
import com.restaurant.backend.entity.UserRole;
import com.restaurant.backend.repository.AppUserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

/**
 * Creates the first admin account from ADMIN_USERNAME / ADMIN_PASSWORD when it
 * does not exist. Additional staff users are managed from the admin console.
 */
@Component
public class AuthBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(AuthBootstrap.class);
    private static final String DEFAULT_PASSWORD = "admin123";

    private final AppUserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminUsername;
    private final String adminPassword;

    public AuthBootstrap(AppUserRepository userRepository,
                         PasswordEncoder passwordEncoder,
                         @Value("${app.security.admin.username:admin}") String adminUsername,
                         @Value("${app.security.admin.password:admin123}") String adminPassword) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminUsername = adminUsername;
        this.adminPassword = adminPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {
        if (userRepository.findByUsername(adminUsername.trim().toLowerCase()).isPresent()) {
            return;
        }
        AppUser admin = new AppUser();
        admin.setUsername(adminUsername.trim().toLowerCase());
        admin.setPasswordHash(passwordEncoder.encode(adminPassword));
        admin.setRole(UserRole.ADMIN);
        userRepository.save(admin);
        if (DEFAULT_PASSWORD.equals(adminPassword)) {
            log.warn("Created the bootstrap admin '{}' with the DEFAULT development password. "
                    + "Set ADMIN_PASSWORD before deploying.", adminUsername);
        } else {
            log.info("Created the bootstrap admin '{}'.", adminUsername);
        }
    }
}
