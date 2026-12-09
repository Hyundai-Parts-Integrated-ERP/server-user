package org.allright.serveruser.support;

import org.allright.serveruser.global.auth.AuthHeaders;
import org.allright.serveruser.user.domain.Role;
import org.allright.serveruser.user.domain.WorkContext;
import org.springframework.test.web.servlet.request.RequestPostProcessor;

public final class GatewayHeaders {

    private GatewayHeaders() { }

    // Gateway가 넣어주는 5개 헤더를 모두 붙인다.
    public static RequestPostProcessor user(String employeeNumber, Role role,
                                            String tenancyCode, WorkContext workContext) {

        return request -> {
            request.addHeader(AuthHeaders.EMPLOYEE_NUMBER, employeeNumber);
            request.addHeader(AuthHeaders.ROLE, role.name());
            request.addHeader(AuthHeaders.TENANCY_TYPE, role.getTenancyType().name());
            request.addHeader(AuthHeaders.TENANCY_CODE, tenancyCode);
            if (workContext != null) {
                request.addHeader(AuthHeaders.WORK_CONTEXT, workContext.name());
            }
            return request;
        };

    }

    public static RequestPostProcessor admin() {
        return user("ADMIN", Role.ADMIN, "HQ", null);
    }

    public static RequestPostProcessor hqUser(String employeeNumber, Role role) {
        return user(employeeNumber, role, "HQ", WorkContext.DESK);
    }

    public static RequestPostProcessor branchUser(String employeeNumber, Role role) {
        return user(employeeNumber, role, "WH-BR-001", WorkContext.DESK);
    }
}