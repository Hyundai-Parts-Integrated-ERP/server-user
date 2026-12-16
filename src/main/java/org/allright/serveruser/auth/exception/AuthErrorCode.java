package org.allright.serveruser.auth.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.allright.serveruser.global.exception.ErrorCode;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum AuthErrorCode implements ErrorCode {

    // 인증
    INVALID_CREDENTIALS(
            HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "사번 또는 비밀번호가 올바르지 않습니다."),
    ACCOUNT_SUSPENDED(
            HttpStatus.FORBIDDEN, "ACCOUNT_SUSPENDED", "정지된 계정입니다. 관리자에게 문의해주세요."),
    PASSWORD_CHANGE_NOT_REQUIRED(
            HttpStatus.CONFLICT, "PASSWORD_CHANGE_NOT_REQUIRED", "초기 비밀번호 변경 대상이 아닙니다."),
    PASSWORD_CHANGE_REQUIRED(
            HttpStatus.FORBIDDEN, "PASSWORD_CHANGE_REQUIRED", "비밀번호를 변경한 후 로그인해 주세요."),

    // 토큰
    TOKEN_EXPIRED(
            HttpStatus.UNAUTHORIZED, "TOKEN_EXPIRED", "토큰이 만료되었습니다."),
    REFRESH_TOKEN_INVALID(
            HttpStatus.UNAUTHORIZED, "REFRESH_TOKEN_INVALID", "유효하지 않은 리프레시 토큰입니다.")

    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
