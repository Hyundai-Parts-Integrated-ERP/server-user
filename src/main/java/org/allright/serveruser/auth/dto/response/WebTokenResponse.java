package org.allright.serveruser.auth.dto.response;

import lombok.Builder;
import org.allright.serveruser.auth.service.dto.IssuedTokens;

@Builder
public record WebTokenResponse(
        String accessToken,
        String tokenType,
        long expiresIn
) {
    public static WebTokenResponse from(IssuedTokens tokens) {
        return WebTokenResponse.builder()
                .accessToken(tokens.accessToken())
                .tokenType("Bearer")
                .expiresIn(tokens.expiresIn())
                .build();
    }
}
