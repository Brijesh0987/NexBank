
package com.nexbank.integration;

import com.nexbank.entity.User;
import com.nexbank.repository.UserRepository;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
class UserRegistrationIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Test
    void registration_shouldPersistUserWithBCryptPassword() throws Exception {

        String email = "integration-" + UUID.randomUUID() + "@example.com";
        String rawPassword = "NexBank@2026Secure";

        String requestBody = """
                {
                    "name": "Alex Morgan",
                    "email": "%s",
                    "password": "%s",
                    "phone": "+919876543210"
                }
                """.formatted(email, rawPassword);

        mockMvc.perform(post("/api/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.email").value(email))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());

        User savedUser = userRepository.findByEmail(email)
                .orElseThrow(() ->
                        new AssertionError("User was not persisted"));

        assertNotEquals(rawPassword, savedUser.getPasswordHash());

        assertTrue(
                passwordEncoder.matches(
                        rawPassword,
                        savedUser.getPasswordHash()
                ),
                "Stored password hash should match the original password"
        );

        assertNotNull(savedUser.getCreatedAt());
    }

    @Test
    void registration_shouldRejectDuplicateEmail() throws Exception {

        String email = "duplicate-" + UUID.randomUUID() + "@example.com";

        String requestBody = """
                {
                    "name": "Alex Morgan",
                    "email": "%s",
                    "password": "NexBank@2026Secure",
                    "phone": "+919876543210"
                }
                """.formatted(email);

        mockMvc.perform(post("/api/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isCreated());

        mockMvc.perform(post("/api/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void registration_shouldRejectInvalidEmail() throws Exception {

        String requestBody = """
                {
                    "name": "Alex Morgan",
                    "email": "invalid-email",
                    "password": "NexBank@2026Secure",
                    "phone": "+919876543210"
                }
                """;

        mockMvc.perform(post("/api/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400));
    }
}
