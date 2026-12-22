package org.allright.serveruser.user.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.allright.serveruser.global.auth.AuthenticatedUser;
import org.allright.serveruser.user.controller.docs.UserControllerDocs;
import org.allright.serveruser.user.dto.request.ChangePasswordRequest;
import org.allright.serveruser.user.dto.response.LoginHistoryResponse;
import org.allright.serveruser.user.dto.response.MyActivitiesResponse;
import org.allright.serveruser.user.dto.response.MyInfoResponse;
import org.allright.serveruser.user.service.MyActivityService;
import org.allright.serveruser.user.service.UserService;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequiredArgsConstructor
@RequestMapping("/api/v1/user/users")
public class UserController implements UserControllerDocs {

    private final UserService userService;
    private final MyActivityService myActivityService;

    @Override
    @PatchMapping("/me/password")
    public ResponseEntity<Void> changePassword(
            @AuthenticationPrincipal AuthenticatedUser user,
            @Valid @RequestBody ChangePasswordRequest req
    ) {
        userService.changePassword(user.employeeNumber(), req);
        return ResponseEntity.noContent().build();
    }

    @Override
    @GetMapping("/me")
    public MyInfoResponse getMyInfo(@AuthenticationPrincipal AuthenticatedUser user) {
        return userService.getMyInfo(user.employeeNumber());
    }

    @Override
    @GetMapping("/me/login-histories")
    public List<LoginHistoryResponse> getMyLoginHistories(
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return userService.getMyLoginHistories(user.employeeNumber());
    }

    @Override
    @GetMapping("/me/activities")
    public MyActivitiesResponse getMyActivities(
            @AuthenticationPrincipal AuthenticatedUser user
    ) {
        return myActivityService.getMyActivities(user);
    }
}
