package org.allright.serveruser.auth.dto;

import lombok.Builder;
import org.allright.serveruser.auth.service.dto.IssuedTokens;
import org.allright.serveruser.auth.service.dto.LoginResult;
import org.allright.serveruser.user.dto.UserResponse;

@Builder
public record AppLoginResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresIn,
        long refreshExpiresIn,
        boolean passwordChangeRequired,
        UserResponse user
) {

    public static AppLoginResponse from(LoginResult result) {
        IssuedTokens tokens = result.tokens();
        return AppLoginResponse.builder()
                .accessToken(tokens.accessToken())
                .refreshToken(tokens.refreshToken())
                .tokenType("Bearer")
                .expiresIn(tokens.expiresIn())
                .refreshExpiresIn(tokens.refreshExpiresIn())
                .passwordChangeRequired(result.user().isPasswordChangeRequired())
                .user(UserResponse.from(result.user()))
                .build();
    }
}
