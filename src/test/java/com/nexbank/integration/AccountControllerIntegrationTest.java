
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
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import java.util.UUID;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import static org.junit.jupiter.api.Assertions.*;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;

import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AccountControllerIntegrationTest {

    private static final String PASSWORD = "NexBank@2026Secure";

    private static final Pattern TOKEN_PATTERN =
            Pattern.compile("\"accessToken\"\\s*:\\s*\"([^\"]+)\"");

    private static final Pattern ACCOUNT_NUMBER_PATTERN =
            Pattern.compile("\"accountNumber\"\\s*:\\s*\"([^\"]+)\"");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    // Create a customer directly in the test database
    private User createCustomer() {

        User user = new User(
                "Test Customer",
                "account-" + UUID.randomUUID() + "@example.com",
                passwordEncoder.encode(PASSWORD),
                "+919876543210"
        );

        return userRepository.saveAndFlush(user);
    }

    // Login and obtain an actual JWT
    private String login(User user) throws Exception {

        String requestBody = """
                {
                    "email": "%s",
                    "password": "%s"
                }
                """.formatted(user.getEmail(), PASSWORD);

        MvcResult result = mockMvc.perform(
                        post("/api/auth/login")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content(requestBody)
                )
                .andExpect(status().isOk())
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();

        Matcher matcher = TOKEN_PATTERN.matcher(responseBody);

        assertTrue(matcher.find(), "JWT access token should be returned");

        return matcher.group(1);
    }

    // Open an account using an authenticated customer
    private String openSavingsAccount(String token) throws Exception {

        MvcResult result = mockMvc.perform(
                        post("/api/accounts")
                                .header("Authorization", "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "accountType": "SAVINGS"
                                        }
                                        """)
                )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.accountType").value("SAVINGS"))
                .andExpect(jsonPath("$.status").value("ACTIVE"))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andExpect(jsonPath("$.balance").value(0.0))
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();

        Matcher matcher = ACCOUNT_NUMBER_PATTERN.matcher(responseBody);

        assertTrue(matcher.find(), "Account number should be returned");

        return matcher.group(1);
    }

    @Test
    void openAccount_shouldCreateAccountForAuthenticatedCustomer()
            throws Exception {

        User user = createCustomer();
        String token = login(user);

        MvcResult result = mockMvc.perform(
                        post("/api/accounts")
                                .header("Authorization", "Bearer " + token)
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "accountType": "SAVINGS"
                                        }
                                        """)
                )
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.userId").value(user.getId()))
                .andExpect(jsonPath("$.accountType").value("SAVINGS"))
                .andExpect(jsonPath("$.balance").value(0.0))
                .andExpect(jsonPath("$.currency").value("INR"))
                .andReturn();

        String body = result.getResponse().getContentAsString();

        Matcher matcher = ACCOUNT_NUMBER_PATTERN.matcher(body);

        assertTrue(matcher.find());

        assertTrue(
                matcher.group(1).matches("\\d{12}"),
                "Account number should contain exactly 12 digits"
        );
    }

    @Test
    void getMyAccounts_shouldReturnOnlyAuthenticatedCustomersAccounts()
            throws Exception {

        User customerOne = createCustomer();
        User customerTwo = createCustomer();

        String tokenOne = login(customerOne);
        String tokenTwo = login(customerTwo);

        String accountOne = openSavingsAccount(tokenOne);

        openSavingsAccount(tokenTwo);

        mockMvc.perform(
                        get("/api/accounts")
                                .header("Authorization", "Bearer " + tokenOne)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.length()").value(1))
                .andExpect(jsonPath("$[0].accountNumber")
                        .value(accountOne))
                .andExpect(jsonPath("$[0].userId")
                        .value(customerOne.getId()));
    }

    @Test
    void getAccountByNumber_shouldReturnAccountForOwner()
            throws Exception {

        User user = createCustomer();
        String token = login(user);

        String accountNumber = openSavingsAccount(token);

        mockMvc.perform(
                        get("/api/accounts/{accountNumber}", accountNumber)
                                .header("Authorization", "Bearer " + token)
                )
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountNumber").value(accountNumber))
                .andExpect(jsonPath("$.userId").value(user.getId()));
    }

    @Test
    void getAccountByNumber_shouldRejectAnotherCustomersAccount()
            throws Exception {

        User owner = createCustomer();
        User anotherCustomer = createCustomer();

        String ownerToken = login(owner);
        String anotherCustomerToken = login(anotherCustomer);

        String accountNumber = openSavingsAccount(ownerToken);

        mockMvc.perform(
                        get("/api/accounts/{accountNumber}", accountNumber)
                                .header(
                                        "Authorization",
                                        "Bearer " + anotherCustomerToken
                                )
                )
                .andExpect(status().isNotFound());
    }

    @Test
    void accountEndpoint_shouldRejectUnauthenticatedRequests()
            throws Exception {

        mockMvc.perform(
                        post("/api/accounts")
                                .contentType(MediaType.APPLICATION_JSON)
                                .content("""
                                        {
                                            "accountType": "SAVINGS"
                                        }
                                        """)
                )
                .andExpect(status().isUnauthorized());

        mockMvc.perform(get("/api/accounts"))
                .andExpect(status().isUnauthorized());
    }
}
