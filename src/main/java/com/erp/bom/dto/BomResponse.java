package com.erp.bom.dto;

import com.erp.common.enums.BomStatus;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@Builder
public class BomResponse {
    private Long id;
    private Long finishedProductId;
    private String finishedProductCode;
    private String finishedProductName;
    private String finishedProductUnitSymbol;
    private String bomCode;
    private Integer version;
    private String description;
    private BomStatus status;
    private List<BomItemResponse> items;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
}
