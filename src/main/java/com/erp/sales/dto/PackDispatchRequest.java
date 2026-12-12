package com.erp.sales.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class PackDispatchRequest {

    @Min(value = 1, message = "Package count must be at least 1")
    private Integer packageCount;

    @Size(max = 150)
    private String transporterName;

    @Size(max = 120)
    private String trackingNumber;

    @Size(max = 500)
    private String packingRemarks;

    private Boolean paymentConfirmed;

    @Size(max = 30)
    private String paymentStatus;

    @Size(max = 400)
    private String paymentRemarks;
}
