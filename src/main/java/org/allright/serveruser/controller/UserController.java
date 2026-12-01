package org.allright.serveruser.controller;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.allright.serveruser.dto.ChangePasswordRequest;
import org.allright.serveruser.dto.MyInfoResponse;
import org.allright.serveruser.dto.UserResponse;
import org.allright.serveruser.global.auth.AuthHeaders;
import org.allright.serveruser.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@Tag(name = "User", description = "사용자 관련 작업")
@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/user/users")
public class UserController {

    private final UserService userService;

    @Operation(summary = "사원 비밀번호 변경", description = "사원 본인의 비밀번호를 변경할 수 있도록 한다.")
    @PatchMapping("/me/password")
    public ResponseEntity<Void> changePassword(
            @RequestHeader(AuthHeaders.EMPLOYEE_NUMBER) String employeeNumber,
            @Valid @RequestBody ChangePasswordRequest req
    ) {
        userService.changePassword(employeeNumber, req);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/me")
    public MyInfoResponse getMyInfo(@RequestHeader(AuthHeaders.EMPLOYEE_NUMBER) String employeeNumber) {
        return userService.getMyInfo(employeeNumber);
    }
}
