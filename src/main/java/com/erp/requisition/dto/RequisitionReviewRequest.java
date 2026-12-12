package com.erp.requisition.dto;

import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RequisitionReviewRequest {

    @Size(max = 500, message = "Remarks must not exceed 500 characters")
    private String remarks;
}
