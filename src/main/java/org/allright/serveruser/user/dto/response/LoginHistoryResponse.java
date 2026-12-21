package org.allright.serveruser.user.dto.response;

import lombok.Builder;
import org.allright.serveruser.auth.domain.ClientType;
import org.allright.serveruser.global.util.UserAgentParser;
import org.allright.serveruser.user.domain.LoginHistory;

import java.time.OffsetDateTime;

@Builder
public record LoginHistoryResponse(
        String tenancyCode,
        String tenancyName,
        ClientType clientType,
        String device,
        OffsetDateTime loggedInAt
) {

    public static LoginHistoryResponse from(LoginHistory loginHistory) {
        return LoginHistoryResponse.builder()
                .tenancyCode(loginHistory.getTenancyCode())
                .tenancyName(loginHistory.getTenancyName())
                .clientType(loginHistory.getClientType())
                .device(UserAgentParser.describe(
                        loginHistory.getClientType(), loginHistory.getUserAgent()))
                .loggedInAt(loginHistory.getLoggedInAt())
                .build();
    }
}
