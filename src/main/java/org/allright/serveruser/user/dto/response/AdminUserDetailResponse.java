package org.allright.serveruser.user.dto.response;

import lombok.Builder;
import org.allright.serveruser.user.domain.*;

import java.time.OffsetDateTime;

@Builder
public record AdminUserDetailResponse(
        String employeeNumber,
        String name,
        String email,
        Role role,
        TenancyType tenancyType,
        String tenancyCode,
        String tenancyName,
        String position,
        WorkContext workContext,
        UserStatus status,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt,
        OffsetDateTime lastLoginAt,
        OffsetDateTime passwordChangedAt
) {
    public static AdminUserDetailResponse from(User user) {
        return AdminUserDetailResponse.builder()
                .employeeNumber(user.getEmployeeNumber())
                .name(user.getName())
                .email(user.getEmail())
                .role(user.getRole())
                .tenancyType(user.getTenancyType())
                .tenancyCode(user.getTenancyCode())
                .tenancyName(user.getTenancyName())
                .position(user.getPosition())
                .workContext(user.getWorkContext())
                .status(user.getStatus())
                .createdAt(user.getCreatedAt())
                .updatedAt(user.getUpdatedAt())
                .lastLoginAt(user.getLastLoginAt())
                .passwordChangedAt(user.getPasswordChangedAt())
                .build()
                ;
    }
}
