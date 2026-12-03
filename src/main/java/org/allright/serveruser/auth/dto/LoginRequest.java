package org.allright.serveruser.auth.dto;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @NotBlank String employeeNumber,
        @NotBlank String password
) { }
