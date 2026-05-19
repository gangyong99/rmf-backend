package com.rmfbackend.service.order;

import com.rmfbackend.api.order.dto.CleanupRequest;
import com.rmfbackend.api.order.dto.OrderResponse;
import com.rmfbackend.domain.entity.Cart;
import com.rmfbackend.domain.entity.Order;
import com.rmfbackend.domain.entity.OrderStatusLog;
import com.rmfbackend.domain.enums.CartLocationStatus;
import com.rmfbackend.domain.enums.CartStatus;
import com.rmfbackend.domain.enums.OrderStatus;
import com.rmfbackend.domain.enums.OrderType;
import com.rmfbackend.exception.BusinessException;
import com.rmfbackend.exception.ErrorCode;
import com.rmfbackend.repository.CartRepository;
import com.rmfbackend.repository.OrderRepository;
import com.rmfbackend.repository.OrderStatusLogRepository;
import com.rmfbackend.service.reservation.NodeReservationService;
import com.rmfbackend.support.Clock;
import java.time.Instant;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderCleanupService {

    private static final Set<OrderStatus> CLEANUP_SOURCES = Set.of(
        OrderStatus.MANUAL_COMPLETE, OrderStatus.MANUAL_FAIL, OrderStatus.CANCELLED);

    private final OrderRepository orderRepository;
    private final OrderStatusLogRepository statusLogRepository;
    private final CartRepository cartRepository;
    private final NodeReservationService reservationService;
    private final Clock clock;

    @Transactional
    public OrderResponse cleanup(String orderId, CleanupRequest req) {
        Order order = orderRepository.findByIdForUpdate(orderId)
            .orElseThrow(() -> new BusinessException(ErrorCode.ORDER_NOT_FOUND, "orderId=" + orderId));
        if (!CLEANUP_SOURCES.contains(order.getOrderStatus())) {
            throw new BusinessException(ErrorCode.ORDER_NOT_DISPATCHABLE,
                "cleanup requires MANUAL_*/CANCELLED, was " + order.getOrderStatus());
        }

        Instant now = clock.now();
        reservationService.releaseAll(orderId, now);

        if (order.getCartId() != null) {
            Cart cart = cartRepository.findByIdForUpdate(order.getCartId())
                .orElseThrow(() -> new BusinessException(ErrorCode.CART_NOT_FOUND, "cart=" + order.getCartId()));
            if (req.finalCartNodeId() != null) {
                applyFinalNode(cart, req.finalCartNodeId(), order.getOrderType(), req.isReleaseCart());
            } else if (req.isReleaseCart()) {
                releaseCartByType(cart, order.getOrderType());
            }
            cart.getCurrentOrderId(); // keep cart.current_order_id alone unless we reset
        }

        OrderStatus prev = order.getOrderStatus();
        order.markCleanupDone();
        statusLogRepository.save(OrderStatusLog.builder()
            .orderId(orderId)
            .prevStatus(prev.name())
            .newStatus(OrderStatus.CLEANUP_DONE.name())
            .changedBy("OPERATOR")
            .reason(req.reason() != null ? req.reason() : "cleanup")
            .build());

        return OrderResponse.from(order);
    }

    private void applyFinalNode(Cart cart, String nodeId, OrderType orderType, boolean release) {
        cart.markAtDrop(nodeId, release ? OrderType.CART_RETURN : orderType);
        // markAtDrop already sets currentOrderId=null
    }

    private void releaseCartByType(Cart cart, OrderType orderType) {
        CartStatus target = (orderType == OrderType.CART_DELIVERY) ? CartStatus.IN_USE : CartStatus.IDLE;
        cart.revertReservation(orderType);  // first revert
        // Optional: if reserved->idle/in_use is needed, revertReservation already covers
    }
}
