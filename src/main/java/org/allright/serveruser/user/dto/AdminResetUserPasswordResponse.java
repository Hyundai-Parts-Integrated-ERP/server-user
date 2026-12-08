package org.allright.serveruser.user.dto;

import lombok.Builder;

@Builder
public record AdminResetUserPasswordResponse(
        String temporaryPassword
) {
    public static AdminResetUserPasswordResponse from(String password) {
        return AdminResetUserPasswordResponse.builder()
                .temporaryPassword(password)
                .build();
    }
}
