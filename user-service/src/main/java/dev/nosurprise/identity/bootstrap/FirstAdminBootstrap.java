package dev.nosurprise.identity.bootstrap;

import dev.nosurprise.identity.UserEntity;
import dev.nosurprise.identity.UserService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.stereotype.Component;

import java.util.Locale;

/**
 * First ADMIN bootstrap from APP_ADMIN_EMAIL / APP_ADMIN_PASSWORD (empty env = safe skip).
 * An existing verified user gets the ADMIN role without password/provider rewrite; an existing
 * unverified user is never promoted (protects against privilege escalation through a pre-registered
 * email). A new user is created verified with a bcrypt password.
 */
@Component
public class FirstAdminBootstrap implements ApplicationRunner {

    private static final Logger log = LoggerFactory.getLogger(FirstAdminBootstrap.class);

    private final UserService userService;

    @Value("${app.admin.email:}")
    private String adminEmail;

    @Value("${app.admin.password:}")
    private String adminPassword;

    public FirstAdminBootstrap(UserService userService) {
        this.userService = userService;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (adminEmail == null || adminEmail.isBlank()
                || adminPassword == null || adminPassword.isBlank()) {
            return;
        }
        String email = adminEmail.trim().toLowerCase(Locale.ROOT);
        UserEntity existing = userService.findByEmail(email).orElse(null);
        if (existing != null) {
            if (!existing.isEmailVerified()) {
                log.warn("admin bootstrap: email {} exists but is not verified, ADMIN role not granted", email);
                return;
            }
            userService.ensureAdminRole(existing);
            return;
        }
        userService.createAdminUser(email, adminPassword);
    }
}
