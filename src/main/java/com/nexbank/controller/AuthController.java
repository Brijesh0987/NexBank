
package com.nexbank.controller;

import com.nexbank.dto.AuthResponse;
import com.nexbank.dto.AuthenticatedUserResponse;
import com.nexbank.dto.LoginRequest;
import com.nexbank.service.AuthService;

import jakarta.validation.Valid;

import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/auth")
public class AuthController {

    private final AuthService authService;

    public AuthController(AuthService authService) {
        this.authService = authService;
    }

    // Customer login
    @PostMapping("/login")
    public ResponseEntity<AuthResponse> login(
            @Valid @RequestBody LoginRequest request) {

        AuthResponse response = authService.login(request);

        return ResponseEntity.ok(response);
    }

    // Retrieve the identity of the authenticated customer
    @GetMapping("/me")
    public ResponseEntity<AuthenticatedUserResponse> getCurrentUser(
            @AuthenticationPrincipal Jwt jwt) {

        Number userId = jwt.getClaim("userId");

        AuthenticatedUserResponse response =
                new AuthenticatedUserResponse(
                        userId.longValue(),
                        jwt.getSubject()
                );

        return ResponseEntity.ok(response);
    }
}
