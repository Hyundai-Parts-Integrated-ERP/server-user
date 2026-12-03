package org.allright.serveruser.auth.jwt;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.ResponseCookie;
import org.springframework.stereotype.Component;

@Component
public class RefreshTokenCookie {

    // 만들어진 쿠키가 HTTP 응답 헤더에 실리는 방식 (Set-Cookie 방식)

    // Set-Cookie: refreshToken=eyJhbGc...;
    // Path=/api/v1/user/auth/web;
    // Max-Age=604800;
    // Expires=Thu, 10 Dec 2026 02:19:00 GMT;
    // Secure; HttpOnly;
    // SameSite=Lax

    public static final String NAME = "refreshToken";
    private static final String AUTH_PATH = "/api/v1/user/auth/web";    // 쿠키는 웹 전용

    private final boolean secure;

    // HTTPS가 없는 dev 서버에서는 Secure 쿠키가 저장/전송 되지 않는다.
    // 그런 환경에서는 COOKIE_SECURE=false 로 내려 쓴다.
    public RefreshTokenCookie(@Value("${auth.cookie.secure:true}") boolean secure) {
        this.secure = secure;
    }

    // 쿠키 생성
    // ResponseCookie: Spring이 제공하는 쿠키 클래스
    //      쿠키 속성을 빌더로 조립하고, toString() 호출 시 Set-Cookie 헤더 형식의 문자열을 만들어준다.
    // maxAge: 리프레시 토큰 유효기간
    //      JWT 토큰과 동일한 시간을 사용하면 쿠키 수명과 토큰 수명이 같아진다.
    //      maxAge가 없다면 세션 쿠키가 돼서, 브라우저를 닫는 순간 사라진다. (이 경우 리프레시 토큰 역할을 하지 못함)
    public ResponseCookie create(String token, long maxAgeSeconds) {
        return base(token).maxAge(maxAgeSeconds).build();
    }

    // 쿠키 삭제
    // 쿠키 수명 시간을 0으로 덮어 쓴다.
    public ResponseCookie expire() {
        return base("").maxAge(0).build();
    }

    // httpOnly(true): JS로 해당 쿠키를 읽을 수 없게 한다.
    // secure(true): HTTPS 연결에서만 저장/전송 된다.
    // sameSite("Lax"): 다른 사이트에서 보내는 POST 요청에는 쿠키를 붙이지 않는다. (CSRF)
    // path(): 지정된 경로에만 전송이 가능하도록 한다.
    private ResponseCookie.ResponseCookieBuilder base(String value) {
        return ResponseCookie.from(NAME, value)
                .httpOnly(true)
                .secure(secure)
                .sameSite("Lax")
                .path(AUTH_PATH);
    }
}
