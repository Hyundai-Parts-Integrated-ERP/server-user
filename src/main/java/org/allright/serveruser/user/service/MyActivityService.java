package org.allright.serveruser.user.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.allright.serveruser.global.auth.AuthenticatedUser;
import org.allright.serveruser.global.exception.BusinessException;
import org.allright.serveruser.user.client.OrderActivityInfo;
import org.allright.serveruser.user.client.PurchaseOrderClient;
import org.allright.serveruser.user.client.SalesOrderClient;
import org.allright.serveruser.user.domain.TenancyType;
import org.allright.serveruser.user.dto.response.MyActivitiesResponse;
import org.allright.serveruser.user.dto.response.MyActivityResponse;
import org.allright.serveruser.user.repository.UserRepository;
import org.springframework.stereotype.Service;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.function.Supplier;

@Slf4j
@Service
@RequiredArgsConstructor
public class MyActivityService {

    private static final int LIMIT = 5;
    private static final Comparator<OrderActivityInfo> LATEST_FIRST =
            Comparator.comparing(OrderActivityInfo::occurredAt).reversed();

    private final UserRepository userRepository;

    private final PurchaseOrderClient purchaseOrderClient;
    private final SalesOrderClient salesOrderClient;

    // user DB를 쓰지 않고 외부 서비스만 조회하므로 트랜잭션 미사용
    public MyActivitiesResponse getMyActivities(AuthenticatedUser user) {
        List<OrderActivityInfo> activities = new ArrayList<>();
        List<String> unavailableServices = new ArrayList<>();

        // PO는 본사 업무
        if (user.tenancyType() != TenancyType.BRANCH) {
            fetch("procurement",
                    () -> purchaseOrderClient.findActivities(user.employeeNumber()),
                            activities, unavailableServices);
        }

        fetch("sales", () -> salesOrderClient.findActivities(user.employeeNumber()),
                activities, unavailableServices);

        List<MyActivityResponse> latest = activities.stream()
                .sorted(LATEST_FIRST)
                .limit(LIMIT)
                .map(MyActivityResponse::from)
                .toList();

        return MyActivitiesResponse.of(latest, unavailableServices);
    }

    // Supplier<T>: 호출하면 T를 돌려주는 함수를 담는 타입. 함수형 인터페이스, 인자는 받지 않고 값만 반환
    // 비슷한 함수형 인터페이스로는 Function<T, R>, Consumer<T>, Runnable이 있다.
    private void fetch(
            String service,
            Supplier<List<OrderActivityInfo>> call,
            List<OrderActivityInfo> activities,
            List<String> unavailableServices
    ) {
        try {
            activities.addAll(call.get());
        } catch (BusinessException e) {
            log.warn("내 활동 조회 실패 service={}", service, e);
            unavailableServices.add(service);
        }
    }
}
