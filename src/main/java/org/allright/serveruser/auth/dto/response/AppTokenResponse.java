package org.allright.serveruser.auth.dto.response;

import lombok.Builder;
import org.allright.serveruser.auth.service.dto.IssuedTokens;

@Builder
public record AppTokenResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresIn,
        long refreshExpiresIn
) {
    public static AppTokenResponse from(IssuedTokens tokens) {
        return AppTokenResponse.builder()
                .accessToken(tokens.accessToken())
                .refreshToken(tokens.refreshToken())
                .tokenType("Bearer")
                .expiresIn(tokens.expiresIn())
                .refreshExpiresIn(tokens.refreshExpiresIn())
                .build();
    }
}
