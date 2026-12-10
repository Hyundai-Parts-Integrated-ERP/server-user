package org.allright.serveruser.user.controller;

import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.allright.serveruser.global.auth.AuthHeaders;
import org.allright.serveruser.user.controller.docs.InternalUserControllerDocs;
import org.allright.serveruser.user.dto.InternalUserResponse;
import org.allright.serveruser.user.dto.InternalUserSearchRequest;
import org.allright.serveruser.user.dto.InternalUserNameResponse;
import org.allright.serveruser.user.service.InternalUserService;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@Slf4j
@RestController
@RequiredArgsConstructor
@RequestMapping("/internal/users")
public class InternalUserController implements InternalUserControllerDocs {

    private final InternalUserService internalUserService;

    @Override
    @GetMapping
    public List<InternalUserResponse> getNotificationUsers(
            @RequestHeader(value = AuthHeaders.USER_ID, required = false) String requesterId,
            @RequestHeader(value = AuthHeaders.TRACE_ID, required = false) String traceId,
            @ModelAttribute InternalUserSearchRequest req
    ) {
        log.info("내부 사용자 조회 traceId={} requester={} role={} tenancyCode={}",
                traceId, requesterId, req.role(), req.tenancyCode());
        return internalUserService.getNotificationUsers(req);
    }

    @Override
    @GetMapping("/names")
    public List<InternalUserNameResponse> getUserNames(@RequestParam List<String> employeeNumbers) {
        return internalUserService.getUserNames(employeeNumbers);
    }
}
