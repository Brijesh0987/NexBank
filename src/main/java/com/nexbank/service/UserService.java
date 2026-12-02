
package com.nexbank.service;

import com.nexbank.dto.RegisterUserRequest;
import com.nexbank.dto.UserResponse;
import com.nexbank.entity.User;
import com.nexbank.exception.EmailAlreadyRegisteredException;
import com.nexbank.exception.InvalidPasswordException;
import com.nexbank.repository.UserRepository;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Service
public class UserService {

    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;

    public UserService(
            UserRepository userRepository,
            PasswordEncoder passwordEncoder) {
        this.userRepository = userRepository;
        this.passwordEncoder = passwordEncoder;
    }

    @Transactional
    public UserResponse registerUser(RegisterUserRequest request) {

        // Normalize email to prevent case-sensitive duplicates
        String normalizedEmail = request.email()
                .trim()
                .toLowerCase(Locale.ROOT);

        // Check whether email is already registered
        if (userRepository.existsByEmailIgnoreCase(normalizedEmail)) {
            throw new EmailAlreadyRegisteredException();
        }

        // Validate BCrypt's 72-byte password input limit
        String rawPassword = request.password();

        int passwordBytes = rawPassword
                .getBytes(StandardCharsets.UTF_8).length;

        if (passwordBytes > 72) {
            throw new InvalidPasswordException();
        }

        // Hash password before storing it
        String hashedPassword = passwordEncoder.encode(rawPassword);

        // Normalize customer information
        String normalizedName = request.name().trim();

        String phone = request.phone() == null
                || request.phone().isBlank()
                ? null
                : request.phone().trim();

        // Create and save user
        User user = new User(
                normalizedName,
                normalizedEmail,
                hashedPassword,
                phone
        );

        User savedUser = userRepository.save(user);

        // Return safe response without password information
        return UserResponse.from(savedUser);
    }
}
