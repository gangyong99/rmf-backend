package com.rmfbackend.api.order.dto;

import com.rmfbackend.domain.enums.RequesterType;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import java.util.Map;

public record CreateCartDeliveryRequest(
    @NotBlank String cartId,
    @NotBlank String pickNodeId,
    @NotBlank String dropNodeId,
    @NotNull RequesterType requesterType,
    Integer priority,
    Map<String, Object> metadata,
    Boolean autoDispatch
) {
    public boolean isAutoDispatch() {
        return autoDispatch == null || autoDispatch;
    }
}
