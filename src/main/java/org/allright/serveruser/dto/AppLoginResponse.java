package org.allright.serveruser.dto;

import lombok.Builder;
import org.allright.serveruser.entity.User;
import org.allright.serveruser.service.dto.IssuedTokens;
import org.allright.serveruser.service.dto.LoginResult;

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
