package org.allright.serveruser.user.domain;

import lombok.Getter;
import lombok.RequiredArgsConstructor;

@RequiredArgsConstructor
@Getter
public enum Role {
    ADMIN(TenancyType.HQ),
    HQ_MANAGER(TenancyType.HQ),
    HQ_STAFF(TenancyType.HQ),
    BRANCH_MANAGER(TenancyType.BRANCH),
    BRANCH_STAFF(TenancyType.BRANCH);

    private final TenancyType tenancyType;

    public boolean isCompatibleWith(String tenancyCode) {
        boolean isHqCode = "HQ".equals(tenancyCode);
        return tenancyType == TenancyType.HQ ? isHqCode : !isHqCode;
    }
}
