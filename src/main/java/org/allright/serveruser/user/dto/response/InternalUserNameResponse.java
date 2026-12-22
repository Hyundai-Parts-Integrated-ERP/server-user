package org.allright.serveruser.user.dto.response;

import lombok.Builder;
import org.allright.serveruser.user.domain.User;

@Builder
public record InternalUserNameResponse(
        String employeeNumber,
        String name
) {
    public static InternalUserNameResponse from(User user) {
        return InternalUserNameResponse.builder()
                .employeeNumber(user.getEmployeeNumber())
                .name(user.getName())
                .build();
    }
}
