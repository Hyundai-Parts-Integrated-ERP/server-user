package org.allright.serveruser.auth.dto.response;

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
                .accessToken(token != null ? token.accessToken() : null)
                .tokenType(token != null ? "Bearer" : null)
                .expiresIn(token != null ? token.expiresIn() : 0)
                .passwordChangeRequired(result.user().isPasswordChangeRequired())
                .user(LoginResponse.from(result.user()))
                .build();
    }
}
