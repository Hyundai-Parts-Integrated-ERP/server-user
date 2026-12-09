package org.allright.serveruser.global.auth;

import lombok.AccessLevel;
import lombok.NoArgsConstructor;

@NoArgsConstructor(access = AccessLevel.PRIVATE)
public final class AuthHeaders {

    public static final String EMPLOYEE_NUMBER = "X-Employee-Number";
    public static final String ROLE = "X-User-Role";
    public static final String TENANCY_TYPE = "X-Tenancy-Type";
    public static final String TENANCY_CODE = "X-Tenancy-Code";
    public static final String WORK_CONTEXT = "X-Work-Context";

    public static final String INTERNAL_TOKEN = "X-Internal-Token";
    public static final String USER_ID = "X-User-Id";
    public static final String TRACE_ID = "X-Trace-Id";
}
