package org.allright.serveruser.dto;

import jakarta.validation.constraints.NotBlank;

public record LoginRequest(
        @NotBlank String employeeNumber,
        @NotBlank String password
) { }
