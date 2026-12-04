
package com.nexbank.dto;

public record AuthResponse(

        String accessToken,

        String tokenType,

        long expiresInSeconds,

        Long userId,

        String email

) {
}
