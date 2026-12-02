
package com.nexbank.security;

import com.nexbank.entity.User;
import com.nexbank.repository.UserRepository;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;

import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.annotation.Transactional;

import javax.crypto.spec.SecretKeySpec;

import java.time.Instant;
import java.util.List;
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
class AuthenticationIntegrationTest {

    private static final String PASSWORD = "NexBank@2026Secure";

    private static final Pattern TOKEN_PATTERN =
            Pattern.compile("\"accessToken\"\\s*:\\s*\"([^\"]+)\"");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private JwtDecoder jwtDecoder;

    private User testUser;

    @BeforeEach
    void setUp() {

        testUser = new User(
                "Test Customer",
                "auth-" + UUID.randomUUID() + "@example.com",
                passwordEncoder.encode(PASSWORD),
                "+919876543210"
        );

        testUser = userRepository.saveAndFlush(testUser);
    }

    // 1. Successful login and access to authenticated profile
    @Test
    void login_shouldGenerateValidJwtAndAllowProfileAccess()
            throws Exception {

        MvcResult result = mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginRequest(
                                testUser.getEmail(),
                                PASSWORD
                        )))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.tokenType").value("Bearer"))
                .andExpect(jsonPath("$.expiresInSeconds").value(900))
                .andExpect(jsonPath("$.userId").value(testUser.getId()))
                .andReturn();

        String responseBody = result.getResponse().getContentAsString();

        Matcher matcher = TOKEN_PATTERN.matcher(responseBody);

        assertTrue(matcher.find(), "Access token should be present");

        String token = matcher.group(1);

        var decodedJwt = jwtDecoder.decode(token);

        assertEquals(testUser.getEmail(), decodedJwt.getSubject());
        assertEquals(
                "https://nexbank.example",
                decodedJwt.getIssuer().toString()
        );
        assertEquals(List.of("nexbank-api"), decodedJwt.getAudience());

        Number tokenUserId = decodedJwt.getClaim("userId");

        assertEquals(testUser.getId(), tokenUserId.longValue());

        assertTrue(
                decodedJwt.getExpiresAt().isAfter(Instant.now())
        );

        // Use the JWT to access the protected profile endpoint
        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.userId").value(testUser.getId()))
                .andExpect(jsonPath("$.email").value(testUser.getEmail()));
    }

    // 2. Incorrect password must be rejected
    @Test
    void login_shouldRejectIncorrectPassword() throws Exception {

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginRequest(
                                testUser.getEmail(),
                                "WrongPassword123!"
                        )))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message")
                        .value("Invalid email or password."));
    }

    // 3. Unknown email must return the same generic error
    @Test
    void login_shouldRejectUnknownEmail() throws Exception {

        mockMvc.perform(post("/api/auth/login")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(loginRequest(
                                "unknown@example.com",
                                PASSWORD
                        )))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.message")
                        .value("Invalid email or password."));
    }

    // 4. Profile endpoint must require authentication
    @Test
    void profile_shouldRejectRequestWithoutToken() throws Exception {

        mockMvc.perform(get("/api/auth/me"))
                .andExpect(status().isUnauthorized());
    }

    // 5. Malformed JWT must be rejected
    @Test
    void profile_shouldRejectMalformedToken() throws Exception {

        assertUnauthorizedToken("this-is-not-a-valid-jwt");
    }

    // 6. Expired JWT must be rejected
    @Test
    void profile_shouldRejectExpiredToken() throws Exception {

        Instant now = Instant.now();

        String expiredToken = createToken(
                "https://nexbank.example",
                List.of("nexbank-api"),
                now.minusSeconds(600),
                now.minusSeconds(300),
                jwtEncoder
        );

        assertUnauthorizedToken(expiredToken);
    }

    // 7. Token with incorrect issuer must be rejected
    @Test
    void profile_shouldRejectTokenWithWrongIssuer() throws Exception {

        Instant now = Instant.now();

        String token = createToken(
                "https://untrusted.example",
                List.of("nexbank-api"),
                now.minusSeconds(10),
                now.plusSeconds(900),
                jwtEncoder
        );

        assertUnauthorizedToken(token);
    }

    // 8. Token with incorrect audience must be rejected
    @Test
    void profile_shouldRejectTokenWithWrongAudience() throws Exception {

        Instant now = Instant.now();

        String token = createToken(
                "https://nexbank.example",
                List.of("another-api"),
                now.minusSeconds(10),
                now.plusSeconds(900),
                jwtEncoder
        );

        assertUnauthorizedToken(token);
    }

    // 9. Token signed with an untrusted key must be rejected
    @Test
    void profile_shouldRejectTokenWithInvalidSignature() throws Exception {

        Instant now = Instant.now();

        SecretKeySpec wrongKey = new SecretKeySpec(
                new byte[32],
                "HmacSHA256"
        );

        JwtEncoder forgedEncoder = NimbusJwtEncoder
                .withSecretKey(wrongKey)
                .algorithm(MacAlgorithm.HS256)
                .build();

        String forgedToken = createToken(
                "https://nexbank.example",
                List.of("nexbank-api"),
                now.minusSeconds(10),
                now.plusSeconds(900),
                forgedEncoder
        );

        assertUnauthorizedToken(forgedToken);
    }

    private String loginRequest(String email, String password) {

        return """
                {
                    "email": "%s",
                    "password": "%s"
                }
                """.formatted(email, password);
    }

    private String createToken(
            String issuer,
            List<String> audience,
            Instant issuedAt,
            Instant expiresAt,
            JwtEncoder encoder) {

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(testUser.getEmail())
                .audience(audience)
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .id(UUID.randomUUID().toString())
                .claim("userId", testUser.getId())
                .claim("roles", List.of("ROLE_CUSTOMER"))
                .build();

        JwsHeader header = JwsHeader
                .with(MacAlgorithm.HS256)
                .type("JWT")
                .build();

        return encoder.encode(
                JwtEncoderParameters.from(header, claims)
        ).getTokenValue();
    }

    private void assertUnauthorizedToken(String token)
            throws Exception {

        mockMvc.perform(get("/api/auth/me")
                        .header("Authorization", "Bearer " + token))
                .andExpect(status().isUnauthorized());
    }
}
