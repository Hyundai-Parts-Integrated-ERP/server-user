package org.allright.serveruser.user.client;

import org.allright.serveruser.global.exception.BusinessException;
import org.allright.serveruser.global.exception.CommonErrorCode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.http.MediaType;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.api.Assertions.tuple;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class SalesOrderClientTest {

    private static final String URL =
            "http://sales/internal/sales-orders/activities?employeeNumber=BR001";

    private MockRestServiceServer server;
    private SalesOrderClient salesOrderClient;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        salesOrderClient = new SalesOrderClient(builder, "http://sales", "test-token");
    }

    @Test
    void 사번으로_판매_주문_활동을_조회한다() {
        server.expect(requestTo(URL))
                .andExpect(header("X-Internal-Token", "test-token"))
                .andRespond(withSuccess("""
                        [
                          {"orderType":"SO","orderNumber":"SO-2026-0007","action":"REQUESTED","occurredAt":"2026-12-21T15:30:00+09:00"},
                          {"orderType":"SO","orderNumber":"SO-2026-0006","action":"RECEIVED","occurredAt":"2026-12-21T11:00:00+09:00"}
                        ]
                        """, MediaType.APPLICATION_JSON));

        List<OrderActivityInfo> result = salesOrderClient.findActivities("BR001");

        assertThat(result)
                .extracting(OrderActivityInfo::orderType, OrderActivityInfo::orderNumber, OrderActivityInfo::action)
                .containsExactly(
                        tuple("SO", "SO-2026-0007", "REQUESTED"),
                        tuple("SO", "SO-2026-0006", "RECEIVED"));
        assertThat(result.get(0).occurredAt())
                .isAtSameInstantAs(OffsetDateTime.parse("2026-12-21T15:30:00+09:00"));
        server.verify();
    }

    @Test
    void 활동이_없으면_빈_목록을_반환한다() {
        server.expect(requestTo(URL))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        assertThat(salesOrderClient.findActivities("BR001")).isEmpty();
    }

    @Test
    void Sales가_5xx를_응답하면_연동_실패로_변환한다() {
        server.expect(requestTo(URL))
                .andRespond(withServerError());

        assertThatThrownBy(() -> salesOrderClient.findActivities("BR001"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.UPSTREAM_UNAVAILABLE);
    }
}