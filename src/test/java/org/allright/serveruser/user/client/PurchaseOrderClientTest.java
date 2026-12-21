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
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;

class PurchaseOrderClientTest {

    private static final String URL =
            "http://procurement/internal/purchase-orders/histories?performedBy=HQ001";

    private MockRestServiceServer server;
    private PurchaseOrderClient purchaseOrderClient;

    @BeforeEach
    void setUp() {
        RestClient.Builder builder = RestClient.builder();
        server = MockRestServiceServer.bindTo(builder).build();
        purchaseOrderClient = new PurchaseOrderClient(builder, "http://procurement", "test-token");
    }

    @Test
    void 사번으로_구매_주문_처리_이력을_조회한다() {
        server.expect(requestTo(URL))
                .andExpect(header("X-Internal-Token", "test-token"))
                .andRespond(withSuccess("""
                        [
                          {"poNumber":"PO-2026-0012","action":"CONFIRMED","performedAt":"2026-12-21T14:30:00+09:00"},
                          {"poNumber":"PO-2026-0012","action":"CREATED","performedAt":"2026-12-21T14:10:00+09:00"}
                        ]
                        """, MediaType.APPLICATION_JSON));

        List<PurchaseOrderHistoryInfo> result = purchaseOrderClient.findHistories("HQ001");

        assertThat(result).extracting(PurchaseOrderHistoryInfo::poNumber, PurchaseOrderHistoryInfo::action)
                .containsExactly(
                        org.assertj.core.groups.Tuple.tuple("PO-2026-0012", "CONFIRMED"),
                        org.assertj.core.groups.Tuple.tuple("PO-2026-0012", "CREATED"));
        assertThat(result.get(0).performedAt())
                .isAtSameInstantAs(OffsetDateTime.parse("2026-12-21T14:30:00+09:00"));
        server.verify();
    }

    @Test
    void 이력이_없으면_빈_목록을_반환한다() {
        server.expect(requestTo(URL))
                .andRespond(withSuccess("[]", MediaType.APPLICATION_JSON));

        assertThat(purchaseOrderClient.findHistories("HQ001")).isEmpty();
    }

    @Test
    void Procurement가_5xx를_응답하면_연동_실패로_변환한다() {
        server.expect(requestTo(URL))
                .andRespond(withServerError());

        assertThatThrownBy(() -> purchaseOrderClient.findHistories("HQ001"))
                .isInstanceOf(BusinessException.class)
                .extracting("errorCode")
                .isEqualTo(CommonErrorCode.UPSTREAM_UNAVAILABLE);
    }
}