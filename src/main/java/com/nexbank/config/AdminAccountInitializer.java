
package com.nexbank.config;

import com.nexbank.entity.User;
import com.nexbank.entity.UserRole;
import com.nexbank.repository.UserRepository;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Component
public class AdminAccountInitializer implements ApplicationRunner {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final String adminEmail;
    private final String adminPassword;

    public AdminAccountInitializer(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder,
            @Value("${NEXBANK_ADMIN_EMAIL:}") String adminEmail,
            @Value("${NEXBANK_ADMIN_PASSWORD:}") String adminPassword
    ) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
        this.adminEmail = adminEmail;
        this.adminPassword = adminPassword;
    }

    @Override
    @Transactional
    public void run(ApplicationArguments args) {

        // Do nothing unless administrator provisioning is configured.
        if (adminEmail.isBlank() && adminPassword.isBlank()) {
            return;
        }

        // Both environment variables must be supplied together.
        if (adminEmail.isBlank() || adminPassword.isBlank()) {
            throw new IllegalStateException(
                    "Both NEXBANK_ADMIN_EMAIL and "
                            + "NEXBANK_ADMIN_PASSWORD must be configured."
            );
        }

        String normalizedEmail = adminEmail.trim()
                .toLowerCase(Locale.ROOT);

        if (!normalizedEmail.matches(
                "^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$"
        )) {
            throw new IllegalStateException(
                    "Administrator email address is invalid."
            );
        }

        // Validate password before BCrypt hashing.
        int passwordBytes = adminPassword.getBytes(
                StandardCharsets.UTF_8
        ).length;

        if (adminPassword.length() < 12 || passwordBytes > 72) {
            throw new IllegalStateException(
                    "Administrator password must contain at least "
                            + "12 characters and no more than 72 UTF-8 bytes."
            );
        }

        var existingUser = userRepository.findByEmail(normalizedEmail);

        if (existingUser.isPresent()) {

            // Never silently promote an existing customer.
            if (existingUser.get().getRole() != UserRole.ADMIN) {
                throw new IllegalStateException(
                        "The configured administrator email already "
                                + "belongs to a non-administrator account. "
                                + "Use a separate administrator email."
                );
            }

            // Existing administrator: do not recreate or reset credentials.
            return;
        }

        // Create a new administrator with an encrypted password.
        User administrator = new User(
                "NexBank Administrator",
                normalizedEmail,
                passwordEncoder.encode(adminPassword),
                null,
                UserRole.ADMIN
        );

        userRepository.save(administrator);
    }
}
