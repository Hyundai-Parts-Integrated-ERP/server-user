package org.allright.serveruser.user.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.allright.serveruser.global.dto.PageResponse;
import org.allright.serveruser.user.controller.docs.AdminUserControllerDocs;
import org.allright.serveruser.user.dto.*;
import org.allright.serveruser.user.domain.Role;
import org.allright.serveruser.global.auth.AuthHeaders;
import org.allright.serveruser.global.exception.BusinessException;
import org.allright.serveruser.global.exception.CommonErrorCode;
import org.allright.serveruser.user.service.AdminUserService;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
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

    @Override
    @GetMapping
    public PageResponse<AdminUserSummaryResponse> getUsers(
            @RequestHeader(AuthHeaders.ROLE) String role,
            @Valid @ModelAttribute AdminUserSearchRequest searchRequest,
            @PageableDefault(size = 10, sort = "employeeNumber") Pageable pageable
    ) {
        requireAdmin(role);
        return adminUserService.getUsers(searchRequest, pageable);
    }

    @Override
    @GetMapping("/{employeeNumber}")
    public AdminUserDetailResponse getUser(
            @RequestHeader(AuthHeaders.ROLE) String role,
            @PathVariable String employeeNumber
    ) {
        requireAdmin(role);
        return adminUserService.getUser(employeeNumber);
    }

    @Override
    @PatchMapping("/{employeeNumber}")
    public AdminUserDetailResponse updateUser(
            @RequestHeader(AuthHeaders.ROLE) String role,
            @PathVariable String employeeNumber,
            @Valid @RequestBody AdminUserUpdateRequest req
    ) {
        requireAdmin(role);
        return adminUserService.updateUser(employeeNumber, req);
    }

    private void requireAdmin(String role) {
        if (!Role.ADMIN.name().equals(role)) {
            throw new BusinessException(CommonErrorCode.FORBIDDEN);
        }
    }

    @Override
    @PatchMapping("/{employeeNumber}/status")
    public AdminUserDetailResponse changeUserActive(
            @RequestHeader(AuthHeaders.ROLE) String role,
            @PathVariable String employeeNumber,
            @Valid @RequestBody AdminChangeUserActiveRequest req
    ) {
        requireAdmin(role);
        return adminUserService.changeUserActive(employeeNumber, req);
    }

    @Override
    @PostMapping("/{employeeNumber}/reset-password")
    public AdminResetUserPasswordResponse resetUserPassword(
            @RequestHeader(AuthHeaders.ROLE) String role,
            @PathVariable String employeeNumber
    ) {
        requireAdmin(role);
        return adminUserService.resetUserPassword(employeeNumber);
    }
}
