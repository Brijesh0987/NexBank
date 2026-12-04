
package com.nexbank.service;

import com.nexbank.dto.AuthResponse;
import com.nexbank.dto.LoginRequest;
import com.nexbank.exception.InvalidCredentialsException;
import com.nexbank.security.NexBankUserPrincipal;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;

import org.springframework.stereotype.Service;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

@Service
public class AuthService {

    private final AuthenticationManager authenticationManager;
    private final JwtTokenService jwtTokenService;

    public AuthService(
            AuthenticationManager authenticationManager,
            JwtTokenService jwtTokenService) {

        this.authenticationManager = authenticationManager;
        this.jwtTokenService = jwtTokenService;
    }

    public AuthResponse login(LoginRequest request) {

        // Normalize email address
        String normalizedEmail = request.email()
                .trim()
                .toLowerCase(Locale.ROOT);

        String rawPassword = request.password();

        // Protect against BCrypt's 72-byte input limit
        int passwordBytes = rawPassword
                .getBytes(StandardCharsets.UTF_8)
                .length;

        if (passwordBytes > 72) {
            throw new InvalidCredentialsException();
        }

        try {

            // Authenticate using Spring Security
            Authentication authentication =
                    authenticationManager.authenticate(
                            UsernamePasswordAuthenticationToken.unauthenticated(
                                    normalizedEmail,
                                    rawPassword
                            )
                    );

            // Retrieve authenticated customer
            if (!(authentication.getPrincipal()
                    instanceof NexBankUserPrincipal principal)) {

                throw new IllegalStateException(
                        "Unexpected authenticated principal type."
                );
            }

            // Generate JWT access token
            String accessToken =
                    jwtTokenService.generateAccessToken(principal);

            // Return safe authentication response
            return new AuthResponse(
                    accessToken,
                    "Bearer",
                    jwtTokenService.getAccessTokenTtlSeconds(),
                    principal.getUserId(),
                    principal.getUsername()
            );

        } catch (AuthenticationException ex) {

            // Do not reveal whether email or password was incorrect
            throw new InvalidCredentialsException();
        }
    }
}
