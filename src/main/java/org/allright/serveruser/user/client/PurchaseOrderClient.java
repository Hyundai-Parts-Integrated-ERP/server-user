package org.allright.serveruser.user.client;

import org.allright.serveruser.global.auth.AuthHeaders;
import org.allright.serveruser.global.exception.BusinessException;
import org.allright.serveruser.global.exception.CommonErrorCode;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;

@Component
public class PurchaseOrderClient {

    // List<...>.class 가 필요하지만 없는 문법이므로 ParameterizedTypeReference<> 사용
    private static final ParameterizedTypeReference<List<PurchaseOrderActivityInfo>> ACTIVITIES
            = new ParameterizedTypeReference<>() {};

    private final RestClient restClient;

    public PurchaseOrderClient(
            RestClient.Builder builder,
            @Value("${services.procurement.base-url}") String baseUrl,
            @Value("${internal.token}") String internalToken
    ) {
        this.restClient = builder
                .baseUrl(baseUrl)
                .defaultHeader(AuthHeaders.INTERNAL_TOKEN, internalToken)
                .build();
    }

    public List<PurchaseOrderActivityInfo> findActivities(String employeeNumber) {
        try {
            List<PurchaseOrderActivityInfo> activities = restClient.get()
                    .uri(uriBuilder -> uriBuilder       // queryParam을 사용하기 위해 빌더 사용
                            .path("/internal/purchase-orders/activities")
                            .queryParam("employeeNumber", employeeNumber)
                            .build())
                    .retrieve()
                    .body(ACTIVITIES);

            if (activities == null) {
                throw new BusinessException(CommonErrorCode.UPSTREAM_UNAVAILABLE);
            }

            return activities;
        } catch (RestClientException e) {
            throw new BusinessException(CommonErrorCode.UPSTREAM_UNAVAILABLE, e);
        }
    }
}
