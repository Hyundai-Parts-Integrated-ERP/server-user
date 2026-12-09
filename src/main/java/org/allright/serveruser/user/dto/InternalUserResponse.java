package org.allright.serveruser.user.dto;

import lombok.Builder;
import org.allright.serveruser.user.domain.Role;
import org.allright.serveruser.user.domain.TenancyType;
import org.allright.serveruser.user.domain.User;
import org.allright.serveruser.user.domain.UserStatus;

@Builder
public record InternalUserResponse(
        String employeeNumber,
        String name,
        Role role,
        String branchCode,
        UserStatus status
) {
    public static InternalUserResponse from(User user) {
        return InternalUserResponse.builder()
                .employeeNumber(user.getEmployeeNumber())
                .name(user.getName())
                .role(user.getRole())
                .branchCode(user.getTenancyType() == TenancyType.HQ ? null : user.getTenancyCode())
                .status(user.getStatus())
                .build();
    }
}
