package org.allright.serveruser.user.dto.request;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.allright.serveruser.user.domain.Role;
import org.allright.serveruser.user.domain.UserStatus;

public record InternalUserSearchRequest(
        @NotNull Role role,
        @Size(max = 30) String tenancyCode,
        UserStatus status
) {
    public UserStatus statusOrDefault() {
        return status != null ? status : UserStatus.ACTIVE;
    }
}
