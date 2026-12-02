package org.allright.serveruser.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.allright.serveruser.global.exception.ErrorCode;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum UserErrorCode implements ErrorCode {

    // 인증
    INVALID_CREDENTIALS(
            HttpStatus.UNAUTHORIZED, "INVALID_CREDENTIALS", "사번 또는 비밀번호가 올바르지 않습니다."),
    ACCOUNT_SUSPENDED(
            HttpStatus.FORBIDDEN, "ACCOUNT_SUSPENDED", "정지된 계정입니다. 관리자에게 문의해주세요."
    ),

    // 토큰
    TOKEN_EXPIRED(
            HttpStatus.UNAUTHORIZED, "TOKEN_EXPIRED", "토큰이 만료되었습니다."),
    REFRESH_TOKEN_INVALID(
            HttpStatus.UNAUTHORIZED, "REFRESH_TOKEN_INVALID", "유효하지 않은 리프레시 토큰입니다."),

    // 시드
    BRANCH_NAME_NOT_FOUND(
            HttpStatus.INTERNAL_SERVER_ERROR, "BRANCH_NAME_NOT_FOUND", "지점 이름 매핑을 찾을 수 없습니다."),

    // 사용자
    USER_NOT_FOUND(
            HttpStatus.NOT_FOUND, "USER_NOT_FOUND", "사용자를 찾을 수 없습니다."),
    INVALID_CURRENT_PASSWORD(
            HttpStatus.BAD_REQUEST, "INVALID_CURRENT_PASSWORD", "현재 비밀번호가 올바르지 않습니다."),
    SAME_AS_CURRENT_PASSWORD(
            HttpStatus.BAD_REQUEST, "SAME_AS_CURRENT_PASSWORD", "새 비밀번호가 현재 비밀번호와 같습니다."),

    // 관리자
    DUPLICATE_EMPLOYEE_NUMBER(
            HttpStatus.CONFLICT, "DUPLICATE_EMPLOYEE_NUMBER", "이미 사용중인 사번입니다."),
    DUPLICATE_EMAIL(
            HttpStatus.CONFLICT, "DUPLICATE_EMAIL", "이미 존재하는 이메일입니다."),
    ROLE_TENANCY_MISMATCH(
            HttpStatus.BAD_REQUEST, "ROLE_TENANCY_MISMATCH", "역할과 소속이 일치하지 않습니다.")
    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
