package org.allright.serveruser.user.dto.request;

import jakarta.validation.constraints.Size;
import org.allright.serveruser.user.domain.Role;
import org.allright.serveruser.user.domain.TenancyType;
import org.allright.serveruser.user.domain.UserStatus;

public record AdminUserSearchRequest(
        @Size(max = 50) String keyword,
        Role role,
        TenancyType tenancyType,
        @Size(max = 30) String tenancyCode,
        UserStatus status
) {
}
