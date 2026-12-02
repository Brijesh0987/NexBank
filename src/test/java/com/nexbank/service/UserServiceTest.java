
package com.nexbank.service;

import com.nexbank.dto.RegisterUserRequest;
import com.nexbank.dto.UserResponse;
import com.nexbank.entity.User;
import com.nexbank.exception.EmailAlreadyRegisteredException;
import com.nexbank.exception.InvalidPasswordException;
import com.nexbank.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;

import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import org.springframework.security.crypto.password.PasswordEncoder;

import java.nio.charset.StandardCharsets;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class UserServiceTest {

    @Mock
    private UserRepository userRepository;

    @Mock
    private PasswordEncoder passwordEncoder;

    private UserService userService;

    @BeforeEach
    void setUp() {
        userService = new UserService(
                userRepository,
                passwordEncoder
        );
    }

    @Test
    void registerUser_shouldCreateUserSuccessfully() {

        RegisterUserRequest request = new RegisterUserRequest(
                " Alice Smith ",
                " Alice@Example.com ",
                "StrongPassword123!",
                "+919876543210"
        );

        when(userRepository.existsByEmailIgnoreCase(
                "alice@example.com"
        )).thenReturn(false);

        when(passwordEncoder.encode("StrongPassword123!"))
                .thenReturn("bcrypt-hashed-password");

        when(userRepository.save(any(User.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        UserResponse response = userService.registerUser(request);

        ArgumentCaptor<User> userCaptor =
                ArgumentCaptor.forClass(User.class);

        verify(userRepository).save(userCaptor.capture());

        User savedUser = userCaptor.getValue();

        assertEquals("Alice Smith", savedUser.getName());
        assertEquals("alice@example.com", savedUser.getEmail());
        assertEquals("bcrypt-hashed-password",
                savedUser.getPasswordHash());

        assertEquals("Alice Smith", response.name());
        assertEquals("alice@example.com", response.email());
        assertEquals("+919876543210", response.phone());

        verify(passwordEncoder).encode("StrongPassword123!");
    }

    @Test
    void registerUser_shouldRejectDuplicateEmail() {

        RegisterUserRequest request = new RegisterUserRequest(
                "Alice Smith",
                "alice@example.com",
                "StrongPassword123!",
                "+919876543210"
        );

        when(userRepository.existsByEmailIgnoreCase(
                "alice@example.com"
        )).thenReturn(true);

        assertThrows(
                EmailAlreadyRegisteredException.class,
                () -> userService.registerUser(request)
        );

        verify(userRepository, never()).save(any(User.class));

        verify(passwordEncoder, never()).encode(any(String.class));
    }

    @Test
    void registerUser_shouldRejectPasswordExceeding72Utf8Bytes() {

        String longPassword = "é".repeat(37);

        assertTrue(
                longPassword.getBytes(StandardCharsets.UTF_8).length > 72
        );

        RegisterUserRequest request = new RegisterUserRequest(
                "Alice Smith",
                "alice@example.com",
                longPassword,
                "+919876543210"
        );

        when(userRepository.existsByEmailIgnoreCase(
                "alice@example.com"
        )).thenReturn(false);

        assertThrows(
                InvalidPasswordException.class,
                () -> userService.registerUser(request)
        );

        verify(passwordEncoder, never()).encode(any(String.class));

        verify(userRepository, never()).save(any(User.class));
    }
}
