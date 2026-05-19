package com.rmfbackend.service.order;

import com.rmfbackend.domain.enums.OrderType;
import com.rmfbackend.domain.enums.RequesterType;
import java.util.Map;

public record OrderCreationCommand(
    OrderType orderType,
    String cartId,
    String pickNodeId,
    String dropNodeId,
    RequesterType requesterType,
    Integer priority,
    Map<String, Object> metadata
) {
}
