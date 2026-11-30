package org.allright.serveruser.dto;

import lombok.Builder;
import org.allright.serveruser.entity.User;

@Builder
public record LoginResponse(
        String accessToken,
        String refreshToken,
        String tokenType,
        long expiresIn,
        long refreshExpiresIn,
        boolean passwordChangeRequired,
        UserResponse user
) {

    public static LoginResponse of(String accessToken, String refreshToken,
                                   long expiresIn, long refreshExpiresIn, User user) {
        return LoginResponse.builder()
                .accessToken(accessToken)
                .refreshToken(refreshToken)
                .tokenType("Bearer")
                .expiresIn(expiresIn)
                .refreshExpiresIn(refreshExpiresIn)
                .passwordChangeRequired(user.isPasswordChangeRequired())
                .user(UserResponse.from(user))
                .build();
    }
}
