package com.erp.role.dto;

import com.erp.common.enums.RoleName;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class RoleResponse {
    private Long id;
    private RoleName name;
    private String description;
}
