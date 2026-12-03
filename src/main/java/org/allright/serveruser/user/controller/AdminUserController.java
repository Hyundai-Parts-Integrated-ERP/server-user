package org.allright.serveruser.user.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.allright.serveruser.user.controller.docs.AdminUserControllerDocs;
import org.allright.serveruser.user.dto.CreateUserRequest;
import org.allright.serveruser.user.dto.CreateUserResponse;
import org.allright.serveruser.user.domain.Role;
import org.allright.serveruser.global.auth.AuthHeaders;
import org.allright.serveruser.global.exception.BusinessException;
import org.allright.serveruser.global.exception.CommonErrorCode;
import org.allright.serveruser.user.service.AdminUserService;
import org.springframework.http.HttpStatus;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/user/admin/users")
public class AdminUserController implements AdminUserControllerDocs {

    private final AdminUserService adminUserService;

    @Override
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
