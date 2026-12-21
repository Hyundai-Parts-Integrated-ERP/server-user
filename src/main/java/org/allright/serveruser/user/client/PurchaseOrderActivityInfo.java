package org.allright.serveruser.user.client;

import java.time.OffsetDateTime;

// Procurement(PO)와 Sales(SO)의 활동 내부 API가 공통으로 응답하는 형식
// action은 서비스에 처리 종류가 추가되어도 변환에 실패하지 않도록 문자열로 받는다.
public record PurchaseOrderActivityInfo(
        String orderType,
        String orderNumber,
        String action,
        OffsetDateTime occurredAt
) { }
