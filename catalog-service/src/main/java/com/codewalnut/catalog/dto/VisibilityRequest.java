package com.codewalnut.catalog.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class VisibilityRequest {
    @NotNull(message = "active must be a boolean value")
    private Boolean active;
}
