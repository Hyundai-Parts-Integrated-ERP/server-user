package org.allright.serveruser.auth.dto.response;

import lombok.Builder;
import org.allright.serveruser.auth.service.dto.IssuedTokens;
import org.allright.serveruser.auth.service.dto.LoginResult;

@Builder
public record AppLoginResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresIn,
        long refreshExpiresIn,
        boolean passwordChangeRequired,
        LoginResponse user
) {

    public static AppLoginResponse from(LoginResult result) {
        IssuedTokens tokens = result.tokens();
        return AppLoginResponse.builder()
                .accessToken(tokens != null ? tokens.accessToken() : null)
                .refreshToken(tokens != null ? tokens.refreshToken() : null)
                .tokenType(tokens != null ? "Bearer" : null)
                .expiresIn(tokens != null ? tokens.expiresIn() : 0)
                .refreshExpiresIn(tokens != null ? tokens.refreshExpiresIn() : 0)
                .passwordChangeRequired(result.user().isPasswordChangeRequired())
                .user(LoginResponse.from(result.user()))
                .build();
    }
}
