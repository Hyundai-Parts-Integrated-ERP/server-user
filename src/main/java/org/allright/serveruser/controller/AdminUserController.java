package org.allright.serveruser.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.allright.serveruser.dto.CreateUserRequest;
import org.allright.serveruser.dto.CreateUserResponse;
import org.allright.serveruser.entity.Role;
import org.allright.serveruser.global.auth.AuthHeaders;
import org.allright.serveruser.global.exception.BusinessException;
import org.allright.serveruser.global.exception.CommonErrorCode;
import org.allright.serveruser.service.AdminUserService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@Tag(name = "Admin User", description = "어드민 전용 사용자 관리 작업")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/user/admin/users")
public class AdminUserController {

    private final AdminUserService adminUserService;

    @Operation(summary = "사용자 등록", description = "어드민이 사용자를 등록하고 임시 비밀번호를 설정한다.")
    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)     // 201
    public CreateUserResponse createUser(
            @RequestHeader(AuthHeaders.ROLE) String role,
            @Valid @RequestBody CreateUserRequest req
    ) {
        // 어드민 권한 확인
        requireAdmin(role);
        return adminUserService.createUser(req);
    }

    private void requireAdmin(String role) {
        if (!Role.ADMIN.name().equals(role)) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
    }
}
