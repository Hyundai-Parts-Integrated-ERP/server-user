package org.allright.serveruser.auth.dto;

import lombok.Builder;
import org.allright.serveruser.auth.service.dto.IssuedTokens;
import org.allright.serveruser.auth.service.dto.LoginResult;

@Builder
public record WebLoginResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        boolean passwordChangeRequired,
        LoginResponse user
) {
    public static WebLoginResponse from(LoginResult result) {
        IssuedTokens token = result.tokens();
        return WebLoginResponse.builder()
                .accessToken(token.accessToken())
                .tokenType("Bearer")
                .expiresIn(token.expiresIn())
                .passwordChangeRequired(result.user().isPasswordChangeRequired())
                .user(LoginResponse.from(result.user()))
                .build();
    }
}
