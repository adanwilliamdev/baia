package com.portfolio.baia.bootstrap;

import com.portfolio.baia.user.Role;
import com.portfolio.baia.user.User;
import com.portfolio.baia.user.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.core.annotation.Order;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;

/** Cria o primeiro PLATFORM_ADMIN a partir de BOOTSTRAP_ADMIN_USERNAME / BOOTSTRAP_ADMIN_PASSWORD. */
@Slf4j
@Component
@Order(2)
@RequiredArgsConstructor
public class BootstrapAdminRunner implements ApplicationRunner {

    private static final int MIN_PASSWORD_LENGTH = 12;

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    @Value("${app.bootstrap.admin-username:}")
    private String username;

    @Value("${app.bootstrap.admin-password:}")
    private String password;

    @Override
    public void run(ApplicationArguments args) {
        if (username.isBlank() || password.isBlank()) {
            return;
        }
        if (userRepository.existsByRole(Role.PLATFORM_ADMIN)) {
            return;
        }
        if (userRepository.existsByUsername(username)) {
            log.warn("Bootstrap admin skipped: username [{}] already exists", username);
            return;
        }
        if (password.length() < MIN_PASSWORD_LENGTH) {
            throw new IllegalStateException("app.bootstrap.admin-password must have at least "
                    + MIN_PASSWORD_LENGTH + " characters (BOOTSTRAP_ADMIN_PASSWORD)");
        }
        User admin = new User();
        admin.setUsername(username);
        admin.setPassword(passwordEncoder.encode(password));
        admin.setRole(Role.PLATFORM_ADMIN);
        userRepository.save(admin);
        log.info("Bootstrap PLATFORM_ADMIN [{}] created", username);
    }
}
