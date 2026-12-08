package org.allright.serveruser.user.dto;

import lombok.Builder;
import org.allright.serveruser.user.domain.Role;
import org.allright.serveruser.user.domain.TenancyType;
import org.allright.serveruser.user.domain.User;
import org.allright.serveruser.user.domain.UserStatus;

import java.time.OffsetDateTime;

@Builder
public record MyInfoResponse(
        String employeeNumber,
        String name,
        String email,
        Role role,
        TenancyType tenancyType,
        String tenancyCode,
        String tenancyName,
        String position,
        UserStatus status,
        OffsetDateTime createdAt,
        OffsetDateTime lastLoginAt,
        OffsetDateTime passwordChangedAt
) {
    public static MyInfoResponse from(User user) {
        return MyInfoResponse.builder()
                .employeeNumber(user.getEmployeeNumber())
                .name(user.getName())
                .email(user.getEmail())
                .role(user.getRole())
                .tenancyType(user.getTenancyType())
                .tenancyCode(user.getTenancyCode())
                .tenancyName(user.getTenancyName())
                .position(user.getPosition())
                .status(user.getStatus())
                .createdAt(user.getCreatedAt())
                .lastLoginAt(user.getLastLoginAt())
                .passwordChangedAt(user.getPasswordChangedAt())
                .build()
                ;
    }
}
