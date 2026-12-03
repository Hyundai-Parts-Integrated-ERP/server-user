package org.allright.serveruser.dto;

import lombok.Builder;
import org.allright.serveruser.service.dto.IssuedTokens;
import org.allright.serveruser.service.dto.LoginResult;

@Builder
public record WebLoginResponse(
        String accessToken,
        String tokenType,
        long expiresIn,
        boolean passwordChangeRequired,
        UserResponse user
) {
    public static WebLoginResponse from(LoginResult result) {
        IssuedTokens token = result.tokens();
        return WebLoginResponse.builder()
                .accessToken(token.accessToken())
                .tokenType("Bearer")
                .expiresIn(token.expiresIn())
                .passwordChangeRequired(result.user().isPasswordChangeRequired())
                .user(UserResponse.from(result.user()))
                .build();
    }
}
