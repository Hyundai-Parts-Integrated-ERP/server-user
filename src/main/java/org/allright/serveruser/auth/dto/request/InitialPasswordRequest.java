package org.allright.serveruser.auth.dto.request;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record InitialPasswordRequest(
        @NotBlank String employeeNumber,
        @NotBlank String currentPassword,
        @NotBlank @Size(min = 8, max = 64) String newPassword
) { }
