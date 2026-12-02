
package com.nexbank.service;

import com.nexbank.security.NexBankUserPrincipal;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Service
public class JwtTokenService {

    private static final String ISSUER = "https://nexbank.example";
    private static final String AUDIENCE = "nexbank-api";

    private final JwtEncoder jwtEncoder;
    private final long accessTokenTtlSeconds;

    public JwtTokenService(
            JwtEncoder jwtEncoder,
            @Value("${nexbank.jwt.access-token-ttl-seconds:900}")
            long accessTokenTtlSeconds) {

        if (accessTokenTtlSeconds <= 0) {
            throw new IllegalArgumentException(
                    "JWT token expiry must be greater than zero."
            );
        }

        this.jwtEncoder = jwtEncoder;
        this.accessTokenTtlSeconds = accessTokenTtlSeconds;
    }

    public String generateAccessToken(
            NexBankUserPrincipal principal) {

        Instant issuedAt = Instant.now();

        Instant expiresAt = issuedAt.plusSeconds(
                accessTokenTtlSeconds
        );

        List<String> authorities = principal.getAuthorities()
                .stream()
                .map(GrantedAuthority::getAuthority)
                .toList();

        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(ISSUER)
                .subject(principal.getUsername())
                .audience(List.of(AUDIENCE))
                .issuedAt(issuedAt)
                .expiresAt(expiresAt)
                .id(UUID.randomUUID().toString())
                .claim("userId", principal.getUserId())
                .claim("roles", authorities)
                .build();

        JwsHeader header = JwsHeader
                .with(MacAlgorithm.HS256)
                .type("JWT")
                .build();

        return jwtEncoder.encode(
                JwtEncoderParameters.from(header, claims)
        ).getTokenValue();
    }

    public long getAccessTokenTtlSeconds() {
        return accessTokenTtlSeconds;
    }
}
