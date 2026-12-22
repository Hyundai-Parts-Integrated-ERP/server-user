package org.allright.serveruser.user.dto.response;

import lombok.Builder;
import org.allright.serveruser.user.client.OrderActivityInfo;

import java.time.OffsetDateTime;

@Builder
public record MyActivityResponse(
        String orderType,
        String orderNumber,
        String action,
        OffsetDateTime occurredAt
) {
    public static MyActivityResponse from(OrderActivityInfo activityInfo) {
        return MyActivityResponse.builder()
                .orderType(activityInfo.orderType())
                .orderNumber(activityInfo.orderNumber())
                .action(activityInfo.action())
                .occurredAt(activityInfo.occurredAt())
                .build();
    }
}
