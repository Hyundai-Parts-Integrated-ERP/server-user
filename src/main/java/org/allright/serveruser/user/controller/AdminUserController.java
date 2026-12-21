package org.allright.serveruser.user.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.allright.serveruser.global.dto.PageResponse;
import org.allright.serveruser.user.controller.docs.AdminUserControllerDocs;
import org.allright.serveruser.user.dto.request.AdminChangeUserActiveRequest;
import org.allright.serveruser.user.dto.request.AdminUserSearchRequest;
import org.allright.serveruser.user.dto.request.AdminUserUpdateRequest;
import org.allright.serveruser.user.dto.request.CreateUserRequest;
import org.allright.serveruser.user.dto.response.AdminResetUserPasswordResponse;
import org.allright.serveruser.user.dto.response.AdminUserDetailResponse;
import org.allright.serveruser.user.dto.response.AdminUserSummaryResponse;
import org.allright.serveruser.user.dto.response.CreateUserResponse;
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
    public CreateUserResponse createUser(@Valid @RequestBody CreateUserRequest req) {
        return adminUserService.createUser(req);
    }

    @Override
    @GetMapping
    public PageResponse<AdminUserSummaryResponse> getUsers(
            @Valid @ModelAttribute AdminUserSearchRequest searchRequest,
            @PageableDefault(size = 10, sort = "employeeNumber") Pageable pageable
    ) {
        return adminUserService.getUsers(searchRequest, pageable);
    }

    @Override
    @GetMapping("/{employeeNumber}")
    public AdminUserDetailResponse getUser(@PathVariable String employeeNumber) {
        return adminUserService.getUser(employeeNumber);
    }

    @Override
    @PatchMapping("/{employeeNumber}")
    public AdminUserDetailResponse updateUser(
            @PathVariable String employeeNumber,
            @Valid @RequestBody AdminUserUpdateRequest req
    ) {
        return adminUserService.updateUser(employeeNumber, req);
    }

    @Override
    @PatchMapping("/{employeeNumber}/status")
    public AdminUserDetailResponse changeUserActive(
            @PathVariable String employeeNumber,
            @Valid @RequestBody AdminChangeUserActiveRequest req
    ) {
        return adminUserService.changeUserActive(employeeNumber, req);
    }

    @Override
    @PostMapping("/{employeeNumber}/reset-password")
    public AdminResetUserPasswordResponse resetUserPassword(@PathVariable String employeeNumber) {
        return adminUserService.resetUserPassword(employeeNumber);
    }
}
