
package com.nexbank.service;

import com.nexbank.dto.AuthResponse;
import com.nexbank.dto.LoginRequest;
import com.nexbank.exception.InvalidCredentialsException;
import com.nexbank.security.NexBankUserPrincipal;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authentication.BadCredentialsException;
import org.springframework.security.core.Authentication;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AuthServiceTest {

    @Mock
    private AuthenticationManager authenticationManager;

    @Mock
    private JwtTokenService jwtTokenService;

    private AuthService authService;

    @BeforeEach
    void setUp() {
        authService = new AuthService(
                authenticationManager,
                jwtTokenService
        );
    }

    @Test
    void login_shouldAuthenticateCustomerAndGenerateToken() {

        LoginRequest request = new LoginRequest(
                " Alice@Example.com ",
                "StrongPassword123!"
        );

        NexBankUserPrincipal principal =
                new NexBankUserPrincipal(
                        10L,
                        "alice@example.com",
                        "hashed-password"
                );

        Authentication authentication = mock(Authentication.class);

        when(authentication.getPrincipal()).thenReturn(principal);

        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenReturn(authentication);

        when(jwtTokenService.generateAccessToken(principal))
                .thenReturn("test.jwt.token");

        when(jwtTokenService.getAccessTokenTtlSeconds())
                .thenReturn(900L);

        AuthResponse response = authService.login(request);

        assertEquals("test.jwt.token", response.accessToken());
        assertEquals("Bearer", response.tokenType());
        assertEquals(900L, response.expiresInSeconds());
        assertEquals(10L, response.userId());
        assertEquals("alice@example.com", response.email());

        ArgumentCaptor<Authentication> captor =
                ArgumentCaptor.forClass(Authentication.class);

        verify(authenticationManager).authenticate(captor.capture());

        assertEquals(
                "alice@example.com",
                captor.getValue().getPrincipal()
        );

        assertEquals(
                "StrongPassword123!",
                captor.getValue().getCredentials()
        );

        verify(jwtTokenService).generateAccessToken(principal);
    }

    @Test
    void login_shouldRejectIncorrectCredentials() {

        LoginRequest request = new LoginRequest(
                "alice@example.com",
                "WrongPassword123!"
        );

        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenThrow(new BadCredentialsException("Authentication failed"));

        assertThrows(
                InvalidCredentialsException.class,
                () -> authService.login(request)
        );

        verifyNoInteractions(jwtTokenService);
    }

    @Test
    void login_shouldRejectPasswordExceeding72Utf8Bytes() {

        String longPassword = "é".repeat(37);

        LoginRequest request = new LoginRequest(
                "alice@example.com",
                longPassword
        );

        assertThrows(
                InvalidCredentialsException.class,
                () -> authService.login(request)
        );

        verifyNoInteractions(authenticationManager);
        verifyNoInteractions(jwtTokenService);
    }

    @Test
    void login_shouldReturnGenericErrorForUnknownCustomer() {

        LoginRequest request = new LoginRequest(
                "unknown@example.com",
                "StrongPassword123!"
        );

        when(authenticationManager.authenticate(any(Authentication.class)))
                .thenThrow(new BadCredentialsException("User not found"));

        InvalidCredentialsException exception = assertThrows(
                InvalidCredentialsException.class,
                () -> authService.login(request)
        );

        assertEquals(
                "Invalid email or password.",
                exception.getMessage()
        );

        verifyNoInteractions(jwtTokenService);
    }
}
