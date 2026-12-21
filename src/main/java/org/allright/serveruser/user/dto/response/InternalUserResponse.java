package org.allright.serveruser.user.dto.response;

import lombok.Builder;
import org.allright.serveruser.user.domain.Role;
import org.allright.serveruser.user.domain.User;
import org.allright.serveruser.user.domain.UserStatus;

@Builder
public record InternalUserResponse(
        String employeeNumber,
        String name,
        Role role,
        String tenancyCode,
        UserStatus status
) {
    public static InternalUserResponse from(User user) {
        return InternalUserResponse.builder()
                .employeeNumber(user.getEmployeeNumber())
                .name(user.getName())
                .role(user.getRole())
                .tenancyCode(user.getTenancyCode())
                .status(user.getStatus())
                .build();
    }
}
