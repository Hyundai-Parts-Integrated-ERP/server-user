package org.allright.serveruser.user.dto.request;

import jakarta.validation.constraints.NotNull;
import org.allright.serveruser.user.domain.UserStatus;

public record AdminChangeUserActiveRequest(
        @NotNull UserStatus status
) { }
