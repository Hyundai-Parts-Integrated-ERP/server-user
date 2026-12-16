package org.allright.serveruser.user.exception;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.allright.serveruser.global.exception.ErrorCode;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum UserErrorCode implements ErrorCode {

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
            HttpStatus.BAD_REQUEST, "ROLE_TENANCY_MISMATCH", "역할과 소속이 일치하지 않습니다."),
    ADMIN_NOT_MODIFIABLE(
            HttpStatus.FORBIDDEN, "ADMIN_NOT_MODIFIABLE", "관리자 계정은 수정할 수 없습니다."),
    SUSPENDED_USER_PASSWORD_RESET(
            HttpStatus.CONFLICT, "SUSPENDED_USER_PASSWORD_RESET", "정지된 사용자는 비밀번호를 재발급할 수 없습니다. 먼저 정지를 해제해 주세요."),

    BRANCH_NOT_FOUND(
            HttpStatus.NOT_FOUND, "BRANCH_NOT_FOUND", "지점을 찾을 수 없습니다."),
    INACTIVE_BRANCH(
            HttpStatus.BAD_REQUEST, "INACTIVE_BRANCH", "사용되지 않는 지점입니다."),
    NOT_BRANCH(
            HttpStatus.BAD_REQUEST, "NOT_BRANCH", "지점 코드가 아닙니다.")

    ;

    private final HttpStatus status;
    private final String code;
    private final String message;
}
