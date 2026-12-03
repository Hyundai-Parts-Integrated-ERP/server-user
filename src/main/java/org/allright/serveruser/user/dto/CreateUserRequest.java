package org.allright.serveruser.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import org.allright.serveruser.user.domain.Role;
import org.allright.serveruser.user.domain.WorkContext;

public record CreateUserRequest(
        @NotBlank @Size(max = 10) String employeeNumber,
        @NotBlank @Size(max = 10) String name,
        @NotBlank @Email @Size(max = 50) String email,
        @NotNull Role role,
        @NotBlank @Size(max = 30) String tenancyCode,       // TenancyType은 role로 결정한다.
        @Size(max = 50) String tenancyName,
        @Size(max = 20) String position,
        WorkContext workContext
) { }
