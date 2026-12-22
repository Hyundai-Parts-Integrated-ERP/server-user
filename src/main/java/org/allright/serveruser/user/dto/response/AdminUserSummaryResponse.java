package org.allright.serveruser.user.dto.response;

import lombok.Builder;
import org.allright.serveruser.user.domain.*;

import java.time.OffsetDateTime;

@Builder
public record AdminUserSummaryResponse(
        String employeeNumber,
        String name,
        String email,
        Role role,
        TenancyType tenancyType,
        String tenancyName,
        String tenancyCode,
        String position,
        WorkContext workContext,
        UserStatus status,
        OffsetDateTime lastLoginAt,
        OffsetDateTime createdAt
) {
    public static AdminUserSummaryResponse from(User user) {
        return AdminUserSummaryResponse.builder()
                .employeeNumber(user.getEmployeeNumber())
                .name(user.getName())
                .email(user.getEmail())
                .role(user.getRole())
                .tenancyType(user.getTenancyType())
                .tenancyName(user.getTenancyName())
                .tenancyCode(user.getTenancyCode())
                .position(user.getPosition())
                .workContext(user.getWorkContext())
                .status(user.getStatus())
                .lastLoginAt(user.getLastLoginAt())
                .createdAt(user.getCreatedAt())
                .build();
    }
}
