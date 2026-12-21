package org.allright.serveruser.user.client;

import java.time.OffsetDateTime;

public record PurchaseOrderHistoryInfo(
        String poNumber,
        String action,
        OffsetDateTime performedAt
) { }
