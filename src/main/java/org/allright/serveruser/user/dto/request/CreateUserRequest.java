package org.allright.serveruser.user.dto.request;

import jakarta.validation.constraints.*;
import org.allright.serveruser.user.domain.Role;
import org.allright.serveruser.user.domain.WorkContext;

public record CreateUserRequest(
        @NotBlank @Size(max = 10)
        @Pattern(regexp = "^[A-Z0-9]+$", message = "사번은 영문 대문자와 숫자만 사용할 수 있습니다.")
        String employeeNumber,
        @NotBlank @Size(max = 10) String name,
        @NotBlank @Email @Size(max = 50) String email,
        @NotNull Role role,
        @NotBlank @Size(max = 30) String tenancyCode,       // TenancyType은 role로 결정한다.
        @NotBlank @Size(max = 50) String tenancyName,
        @Size(max = 20) String position,
        @NotNull WorkContext workContext
) { }
