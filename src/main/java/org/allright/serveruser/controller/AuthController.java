package org.allright.serveruser.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.allright.serveruser.dto.LoginRequest;
import org.allright.serveruser.dto.LoginResponse;
import org.allright.serveruser.dto.RefreshRequest;
import org.allright.serveruser.dto.TokenResponse;
import org.allright.serveruser.service.AuthService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Auth", description = "로그인 · 토큰 재발급 · 로그아웃")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/user/auth")
public class AuthController {

    private final AuthService authService;

    @Operation(summary = "로그인", description = "사번과 비밀번호로 로그인하고 토큰을 발급한다.")
    @PostMapping("/login")
    public LoginResponse login(@Valid @RequestBody LoginRequest req) {
        return authService.login(req);
    }

    @Operation(summary = "토큰 재발급", description = "리프레시 토큰으로 새 토큰을 발급한다.")
    @PostMapping("/refresh")
    public TokenResponse refresh(@Valid @RequestBody RefreshRequest req) {
        return authService.refresh(req);
    }

    @Operation(summary = "로그아웃", description = "로그아웃 하고, 리프레시 토큰을 폐기한다.")
    @PostMapping("/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void logout(@Valid @RequestBody RefreshRequest req) {
        authService.logout(req);
    }
}
