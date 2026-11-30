package org.allright.serveruser.dto;

import lombok.Builder;
import org.allright.serveruser.entity.User;

@Builder
public record LoginResponse(
        String accessToken
) {

    public static LoginResponse of(String accessToken, User user) {
        return LoginResponse.builder()
                .accessToken(accessToken)
                .build();
    }
}
