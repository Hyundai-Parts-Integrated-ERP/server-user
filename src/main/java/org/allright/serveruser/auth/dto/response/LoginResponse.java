package org.allright.serveruser.auth.dto.response;

import lombok.Builder;
import org.allright.serveruser.user.domain.Role;
import org.allright.serveruser.user.domain.TenancyType;
import org.allright.serveruser.user.domain.User;
import org.allright.serveruser.user.domain.UserStatus;

@Builder
public record LoginResponse(
        String employeeNumber,
        String name,
        Role role,
        TenancyType tenancyType,
        String tenancyCode,
        String tenancyName,
        UserStatus status
) {
    public static LoginResponse from(User user) {
        return LoginResponse.builder()
                .employeeNumber(user.getEmployeeNumber())
                .name(user.getName())
                .role(user.getRole())
                .tenancyType(user.getTenancyType())
                .tenancyCode(user.getTenancyCode())
                .tenancyName(user.getTenancyName())
                .status(user.getStatus())
                .build()
                ;
    }
}
