package com.rmfbackend.api.order.dto;

import com.rmfbackend.domain.entity.Order;
import com.rmfbackend.domain.enums.OrderStatus;
import com.rmfbackend.domain.enums.OrderType;
import com.rmfbackend.domain.enums.RequesterType;
import java.time.Instant;

public record OrderResponse(
    String orderId,
    OrderType orderType,
    OrderStatus orderStatus,
    RequesterType requesterType,
    Integer priority,
    String cartId,
    String pickNodeId,
    String dropNodeId,
    String robotId,
    String rmfOrderId,
    Instant createdAt,
    Instant dispatchedAt,
    Instant startedAt,
    Instant completedAt,
    Instant cancelledAt
) {
    public static OrderResponse from(Order o) {
        return new OrderResponse(
            o.getOrderId(), o.getOrderType(), o.getOrderStatus(), o.getRequesterType(),
            o.getPriority(), o.getCartId(), o.getPickNodeId(), o.getDropNodeId(),
            o.getRobotId(), o.getRmfOrderId(),
            o.getCreatedAt(), o.getDispatchedAt(), o.getStartedAt(),
            o.getCompletedAt(), o.getCancelledAt());
    }
}
