package org.allright.serveruser.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.allright.serveruser.dto.LoginRequest;
import org.allright.serveruser.dto.LoginResponse;
import org.allright.serveruser.service.AuthService;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/user/auth")
public class AuthController {

    private final AuthService authService;

    @PostMapping("/login")
    public LoginResponse login(@RequestBody LoginRequest req) {
        return authService.login(req);
    }
}
