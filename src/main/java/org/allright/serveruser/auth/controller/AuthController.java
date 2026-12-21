package org.allright.serveruser.auth.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.allright.serveruser.auth.controller.docs.AuthControllerDocs;
import org.allright.serveruser.auth.domain.ClientType;
import org.allright.serveruser.auth.dto.request.InitialPasswordRequest;
import org.allright.serveruser.auth.dto.request.LoginRequest;
import org.allright.serveruser.auth.dto.request.RefreshRequest;
import org.allright.serveruser.auth.dto.response.AppLoginResponse;
import org.allright.serveruser.auth.dto.response.AppTokenResponse;
import org.allright.serveruser.auth.dto.response.WebLoginResponse;
import org.allright.serveruser.auth.dto.response.WebTokenResponse;
import org.allright.serveruser.auth.exception.AuthErrorCode;
import org.allright.serveruser.global.exception.BusinessException;
import org.allright.serveruser.auth.jwt.RefreshTokenCookie;
import org.allright.serveruser.auth.service.AuthService;
import org.allright.serveruser.auth.service.dto.IssuedTokens;
import org.allright.serveruser.auth.service.dto.LoginResult;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/user/auth")
public class AuthController implements AuthControllerDocs {

    private final AuthService authService;
    private final RefreshTokenCookie refreshTokenCookie;

    // Web: 쿠키 방식

    // 로그인
    @Override
    @PostMapping("/web/login")
    public ResponseEntity<WebLoginResponse> webLogin(
            @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent,
            @Valid @RequestBody LoginRequest req
    ) {
        LoginResult result = authService.login(req, ClientType.WEB, userAgent);

        // PENDING이면 토큰 없음 - 남아 있던 쿠키 삭제
        String cookie = result.tokens() != null
                ? refreshCookie(result.tokens())
                : refreshTokenCookie.expire().toString();

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, cookie)
                .body(WebLoginResponse.from(result));
    }

    // 리프레시 토큰 발급
    @Override
    @PostMapping("/web/refresh")
    public ResponseEntity<WebTokenResponse> webRefresh(
            @CookieValue(name = RefreshTokenCookie.NAME, required = false) String refreshToken
    ) {

        // 리프레시 토큰이 없거나 비어있는 경우
        if (refreshToken == null || refreshToken.isBlank()) {
            throw new BusinessException(AuthErrorCode.REFRESH_TOKEN_INVALID);
        }

        IssuedTokens tokens = authService.refresh(refreshToken, ClientType.WEB);

        return ResponseEntity.ok()
                .header(HttpHeaders.SET_COOKIE, refreshCookie(tokens))
                .body(WebTokenResponse.from(tokens));
    }

    // 로그아웃
    @Override
    @PostMapping("/web/logout")
    public ResponseEntity<Void> webLogout(
            @CookieValue(name = RefreshTokenCookie.NAME, required = false) String refreshToken
    ) {

        // 리프레시 토큰 제거
        if (refreshToken != null && !refreshToken.isEmpty()) {
             authService.logout(refreshToken, ClientType.WEB);
        }

        // 토큰이 있든 없든 브라우저 쿠키는 지운다.
        return ResponseEntity.noContent()
                .header(HttpHeaders.SET_COOKIE, refreshTokenCookie.expire().toString())
                .build();
    }


    // App

    // 로그인
    @Override
    @PostMapping("/app/login")
    public AppLoginResponse appLogin(
            @RequestHeader(value = HttpHeaders.USER_AGENT, required = false) String userAgent,
            @Valid @RequestBody LoginRequest req
    ) {
        return AppLoginResponse.from(authService.login(req, ClientType.APP, userAgent));
    }

    // 리프레시 토큰 발급
    @Override
    @PostMapping("/app/refresh")
    public AppTokenResponse appRefresh(@Valid @RequestBody RefreshRequest req) {
        return AppTokenResponse.from(authService.refresh(req.refreshToken(), ClientType.APP));
    }

    // 로그아웃
    @Override
    @PostMapping("/app/logout")
    @ResponseStatus(HttpStatus.NO_CONTENT)
    public void appLogout(@Valid @RequestBody RefreshRequest req) {
        authService.logout(req.refreshToken(), ClientType.APP);
    }


    // Web 쿠키 생성
    private String refreshCookie(IssuedTokens tokens) {
        return refreshTokenCookie
                .create(tokens.refreshToken(), tokens.refreshExpiresIn()).toString();
    }


    // 첫 비밀번호 변경
    @Override
    @PostMapping("/initial-password")
    public ResponseEntity<Void> changeInitialPassword(
            @Valid @RequestBody InitialPasswordRequest req
    ) {
        authService.changeInitialPassword(req);
        return ResponseEntity.noContent().build();
    }
}
