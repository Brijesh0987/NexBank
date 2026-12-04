
package com.nexbank.dto;

public record AuthenticatedUserResponse(
        Long userId,
        String email
) {
}
