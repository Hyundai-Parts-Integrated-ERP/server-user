package org.allright.serveruser.user.dto.response;

import lombok.Builder;

import java.util.List;

// 조회에 실패한 서비스가 있어도 나머지 활동은 응답하고, 실패한 서비스 이름을 함께 알린다.
@Builder
public record MyActivitiesResponse(
        List<MyActivityResponse> activities,
        List<String> unavailableServices
) {
    public static MyActivitiesResponse of(List<MyActivityResponse> activities,
                                          List<String> unavailableServices) {
        return MyActivitiesResponse.builder()
                .activities(activities)
                .unavailableServices(unavailableServices)
                .build();
    }
}
