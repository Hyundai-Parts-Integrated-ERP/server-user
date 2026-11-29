package org.allright.serveruser.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.allright.serveruser.global.exception.ErrorCode;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum UserErrorCode implements ErrorCode {

    // 토큰
    TOKEN_EXPIRED(
            HttpStatus.UNAUTHORIZED, "TOKEN_EXPIRED", "토큰이 만료되었습니다."),

    // 시드
    BRANCH_NAME_NOT_FOUND(
            HttpStatus.INTERNAL_SERVER_ERROR, "BRANCH_NAME_NOT_FOUND", "지점 이름 매핑을 찾을 수 없습니다.")
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
