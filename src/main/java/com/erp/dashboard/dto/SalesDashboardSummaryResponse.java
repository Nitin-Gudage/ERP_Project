package com.erp.dashboard.dto;

import com.erp.sales.dto.SalesOrderResponse;
import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class SalesDashboardSummaryResponse {
    private long totalMyOrders;
    private long draftOrders;
    private long confirmedOrders;
    private long partiallyDeliveredOrders;
    private long deliveredOrders;
    private long cancelledOrders;
    private long deletedOrders;
    private List<SalesOrderResponse> recentOrders;
}
