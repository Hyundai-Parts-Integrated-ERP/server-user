package org.allright.serveruser.user.dto.request;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.allright.serveruser.user.domain.Role;
import org.allright.serveruser.user.domain.WorkContext;

public record AdminUserUpdateRequest(
        @NotBlank @Size(max = 10) String name,
        @NotBlank @Email @Size(max = 50) String email,
        @NotNull Role role,
        @Size(max = 20) String position,
        @NotBlank @Size(max = 30) String tenancyCode,
        @NotBlank @Size(max = 50) String tenancyName,
        @NotNull WorkContext workContext
) { }