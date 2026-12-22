package org.allright.serveruser.user.service;

import org.allright.serveruser.global.auth.AuthenticatedUser;
import org.allright.serveruser.global.exception.BusinessException;
import org.allright.serveruser.global.exception.CommonErrorCode;
import org.allright.serveruser.user.client.OrderActivityInfo;
import org.allright.serveruser.user.client.PurchaseOrderClient;
import org.allright.serveruser.user.client.SalesOrderClient;
import org.allright.serveruser.user.domain.Role;
import org.allright.serveruser.user.domain.TenancyType;
import org.allright.serveruser.user.domain.WorkContext;
import org.allright.serveruser.user.dto.response.MyActivitiesResponse;
import org.allright.serveruser.user.dto.response.MyActivityResponse;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.tuple;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.verifyNoInteractions;

@ExtendWith(MockitoExtension.class)
class MyActivityServiceTest {

    private static final AuthenticatedUser HQ_USER =
            new AuthenticatedUser("HQ001", Role.HQ_MANAGER, TenancyType.HQ, "HQ", WorkContext.DESK);
    private static final AuthenticatedUser BRANCH_USER =
            new AuthenticatedUser("BR001", Role.BRANCH_STAFF, TenancyType.BRANCH, "WH-BR-001", WorkContext.DESK);

    @Mock
    private PurchaseOrderClient purchaseOrderClient;

    @Mock
    private SalesOrderClient salesOrderClient;

    @InjectMocks
    private MyActivityService myActivityService;

    private static OrderActivityInfo po(String orderNumber, String action, String occurredAt) {
        return new OrderActivityInfo("PO", orderNumber, action, OffsetDateTime.parse(occurredAt));
    }

    private static OrderActivityInfo so(String orderNumber, String action, String occurredAt) {
        return new OrderActivityInfo("SO", orderNumber, action, OffsetDateTime.parse(occurredAt));
    }

    private static BusinessException upstreamUnavailable() {
        return new BusinessException(CommonErrorCode.UPSTREAM_UNAVAILABLE);
    }

    @Test
    @DisplayName("본사 사용자는 PO와 SO 활동을 합쳐 최신순으로 5건만 반환한다")
    void 본사_사용자_PO와_SO를_합친다() {
        given(purchaseOrderClient.findActivities("HQ001")).willReturn(List.of(
                po("PO-2026-0003", "CONFIRMED", "2026-12-21T14:00:00+09:00"),
                po("PO-2026-0002", "CREATED", "2026-12-21T12:00:00+09:00"),
                po("PO-2026-0001", "RECEIVED", "2026-12-21T10:00:00+09:00")));
        given(salesOrderClient.findActivities("HQ001")).willReturn(List.of(
                // 오프셋이 달라도 같은 순간 기준으로 정렬한다. (04:00Z = 13:00+09:00)
                so("SO-2026-0008", "APPROVED", "2026-12-21T04:00:00Z"),
                so("SO-2026-0007", "REJECTED", "2026-12-21T11:00:00+09:00"),
                so("SO-2026-0006", "APPROVED", "2026-12-21T09:00:00+09:00")));

        MyActivitiesResponse result = myActivityService.getMyActivities(HQ_USER);

        assertThat(result.activities())
                .extracting(MyActivityResponse::orderNumber)
                .containsExactly("PO-2026-0003", "SO-2026-0008", "PO-2026-0002", "SO-2026-0007", "PO-2026-0001");
        assertThat(result.unavailableServices()).isEmpty();
    }

    @Test
    @DisplayName("지점 사용자는 PO 활동을 조회하지 않고, 조회 실패로도 표시하지 않는다")
    void 지점_사용자는_PO를_조회하지_않는다() {
        given(salesOrderClient.findActivities("BR001")).willReturn(List.of(
                so("SO-2026-0007", "REQUESTED", "2026-12-21T15:30:00+09:00")));

        MyActivitiesResponse result = myActivityService.getMyActivities(BRANCH_USER);

        assertThat(result.activities())
                .extracting(MyActivityResponse::orderType, MyActivityResponse::orderNumber, MyActivityResponse::action)
                .containsExactly(tuple("SO", "SO-2026-0007", "REQUESTED"));
        assertThat(result.unavailableServices()).isEmpty();
        verifyNoInteractions(purchaseOrderClient);
    }

    @Test
    @DisplayName("Sales 조회에 실패하면 PO 활동만 반환하고 sales를 조회 실패로 표시한다")
    void Sales_조회_실패() {
        given(purchaseOrderClient.findActivities("HQ001")).willReturn(List.of(
                po("PO-2026-0003", "CONFIRMED", "2026-12-21T14:00:00+09:00")));
        given(salesOrderClient.findActivities("HQ001")).willThrow(upstreamUnavailable());

        MyActivitiesResponse result = myActivityService.getMyActivities(HQ_USER);

        assertThat(result.activities()).extracting(MyActivityResponse::orderNumber).containsExactly("PO-2026-0003");
        assertThat(result.unavailableServices()).containsExactly("sales");
    }

    @Test
    @DisplayName("두 서비스 모두 실패하면 빈 활동과 두 서비스를 조회 실패로 반환한다")
    void 모두_조회_실패() {
        given(purchaseOrderClient.findActivities("HQ001")).willThrow(upstreamUnavailable());
        given(salesOrderClient.findActivities("HQ001")).willThrow(upstreamUnavailable());

        MyActivitiesResponse result = myActivityService.getMyActivities(HQ_USER);

        assertThat(result.activities()).isEmpty();
        assertThat(result.unavailableServices()).containsExactly("procurement", "sales");
    }

    @Test
    @DisplayName("활동이 없으면 빈 활동을 반환한다")
    void 활동_없음() {
        given(purchaseOrderClient.findActivities("HQ001")).willReturn(List.of());
        given(salesOrderClient.findActivities("HQ001")).willReturn(List.of());

        MyActivitiesResponse result = myActivityService.getMyActivities(HQ_USER);

        assertThat(result.activities()).isEmpty();
        assertThat(result.unavailableServices()).isEmpty();
    }
}
