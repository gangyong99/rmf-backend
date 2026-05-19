package com.rmfbackend.service.order;

import com.rmfbackend.api.order.dto.OrderResponse;
import com.rmfbackend.client.openrmf.OpenRmfClient;
import com.rmfbackend.domain.entity.Order;
import com.rmfbackend.domain.entity.OrderStatusLog;
import com.rmfbackend.domain.enums.OrderStatus;
import com.rmfbackend.exception.BusinessException;
import com.rmfbackend.exception.ErrorCode;
import com.rmfbackend.repository.OrderRepository;
import com.rmfbackend.repository.OrderStatusLogRepository;
import com.rmfbackend.repository.OrderTaskExecRepository;
import com.rmfbackend.support.Clock;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderManualTransitionService {

    private final OrderRepository orderRepository;
    private final OrderTaskExecRepository execRepository;
    private final OrderStatusLogRepository statusLogRepository;
    private final OpenRmfClient openRmfClient;
    private final Clock clock;

    @Transactional
    public OrderResponse manualComplete(String orderId, String reason) {
        return manualTransition(orderId, reason, true);
    }

    @Transactional
    public OrderResponse manualFail(String orderId, String reason) {
        return manualTransition(orderId, reason, false);
    }

    private OrderResponse manualTransition(String orderId, String reason, boolean complete) {
        Order order = orderRepository.findByIdForUpdate(orderId)
            .orElseThrow(() -> new BusinessException(ErrorCode.ORDER_NOT_FOUND, "orderId=" + orderId));
        if (order.getOrderStatus().isTerminal()) {
            throw new BusinessException(ErrorCode.ORDER_ALREADY_TERMINAL,
                "order=" + orderId + " status=" + order.getOrderStatus());
        }

        // Best-effort RMF cancel
        if (order.getRmfOrderId() != null) {
            try {
                openRmfClient.cancelTask(order.getRmfOrderId(),
                    List.of("source=BACKEND",
                            "backend_order_id=" + orderId,
                            "reason=" + (complete ? "manual_complete" : "manual_fail")));
            } catch (Exception e) {
                log.warn("RMF cancel during manual transition failed orderId={}: {}", orderId, e.getMessage());
            }
        }

        Instant now = clock.now();
        OrderStatus prev = order.getOrderStatus();
        if (complete) order.markManualComplete(now);
        else order.markManualFail(now);

        execRepository.cancelOpenExecs(orderId);
        // Cart/reservations stay untouched; cleanup will handle.

        statusLogRepository.save(OrderStatusLog.builder()
            .orderId(orderId)
            .prevStatus(prev.name())
            .newStatus(order.getOrderStatus().name())
            .changedBy("OPERATOR")
            .reason(reason)
            .build());

        return OrderResponse.from(order);
    }
}
