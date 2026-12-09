package org.allright.serveruser.global.auth;

import org.allright.serveruser.user.domain.Role;
import org.allright.serveruser.user.domain.TenancyType;
import org.allright.serveruser.user.domain.WorkContext;

public record AuthenticatedUser(
        String employeeNumber,
        Role role,
        TenancyType tenancyType,
        String tenancyCode,
        WorkContext workContext
) { }