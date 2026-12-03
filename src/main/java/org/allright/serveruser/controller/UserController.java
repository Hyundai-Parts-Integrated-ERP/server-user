package org.allright.serveruser.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.allright.serveruser.controller.docs.UserControllerDocs;
import org.allright.serveruser.dto.ChangePasswordRequest;
import org.allright.serveruser.dto.MyInfoResponse;
import org.allright.serveruser.dto.UserResponse;
import org.allright.serveruser.global.auth.AuthHeaders;
import org.allright.serveruser.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/user/users")
public class UserController implements UserControllerDocs {

    private final UserService userService;

    @Override
    @PatchMapping("/me/password")
    public ResponseEntity<Void> changePassword(
            @RequestHeader(AuthHeaders.EMPLOYEE_NUMBER) String employeeNumber,
            @Valid @RequestBody ChangePasswordRequest req
    ) {
        userService.changePassword(employeeNumber, req);
        return ResponseEntity.noContent().build();
    }

    @Override
    @GetMapping("/me")
    public MyInfoResponse getMyInfo(@RequestHeader(AuthHeaders.EMPLOYEE_NUMBER) String employeeNumber) {
        return userService.getMyInfo(employeeNumber);
    }
}
