
package com.nexbank.controller;

import com.nexbank.dto.RegisterUserRequest;
import com.nexbank.dto.UserResponse;
import com.nexbank.exception.EmailAlreadyRegisteredException;
import com.nexbank.service.UserService;

import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

import java.time.LocalDateTime;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@WebMvcTest(UserController.class)
class UserControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private UserService userService;

    @Test
    void registerUser_shouldReturn201AndSafeResponse() throws Exception {

        UserResponse response = new UserResponse(
                1L,
                "Alex Morgan",
                "alex.morgan@example.com",
                "+919876543210",
                LocalDateTime.of(2026, 12, 2, 10, 0)
        );

        given(userService.registerUser(any(RegisterUserRequest.class)))
                .willReturn(response);

        mockMvc.perform(post("/api/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": "Alex Morgan",
                                    "email": "alex.morgan@example.com",
                                    "password": "NexBank@2026Secure",
                                    "phone": "+919876543210"
                                }
                                """))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.id").value(1))
                .andExpect(jsonPath("$.name").value("Alex Morgan"))
                .andExpect(jsonPath("$.email")
                        .value("alex.morgan@example.com"))
                .andExpect(jsonPath("$.password").doesNotExist())
                .andExpect(jsonPath("$.passwordHash").doesNotExist());
    }

    @Test
    void registerUser_shouldReturn400ForInvalidEmail() throws Exception {

        mockMvc.perform(post("/api/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": "Alex Morgan",
                                    "email": "invalid-email",
                                    "password": "NexBank@2026Secure",
                                    "phone": "+919876543210"
                                }
                                """))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.status").value(400))
                .andExpect(jsonPath("$.message").exists());

        verifyNoInteractions(userService);
    }

    @Test
    void registerUser_shouldReturn409ForDuplicateEmail() throws Exception {

        given(userService.registerUser(any(RegisterUserRequest.class)))
                .willThrow(new EmailAlreadyRegisteredException());

        mockMvc.perform(post("/api/users/register")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "name": "Alex Morgan",
                                    "email": "alex.morgan@example.com",
                                    "password": "NexBank@2026Secure",
                                    "phone": "+919876543210"
                                }
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409))
                .andExpect(jsonPath("$.message")
                        .value("An account with this email address already exists."));
    }
}
