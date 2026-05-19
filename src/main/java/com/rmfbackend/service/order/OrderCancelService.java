package com.rmfbackend.service.order;

import com.rmfbackend.api.order.dto.OrderResponse;
import com.rmfbackend.client.openrmf.OpenRmfClient;
import com.rmfbackend.domain.entity.Order;
import com.rmfbackend.domain.entity.OrderStatusLog;
import com.rmfbackend.domain.entity.OrderTaskExec;
import com.rmfbackend.domain.enums.OrderStatus;
import com.rmfbackend.domain.enums.PhaseRole;
import com.rmfbackend.domain.enums.TaskStatus;
import com.rmfbackend.exception.BusinessException;
import com.rmfbackend.exception.ErrorCode;
import com.rmfbackend.repository.OrderRepository;
import com.rmfbackend.repository.OrderStatusLogRepository;
import com.rmfbackend.repository.OrderTaskExecRepository;
import com.rmfbackend.service.reservation.CartStateService;
import com.rmfbackend.service.reservation.NodeReservationService;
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
public class OrderCancelService {

    private final OrderRepository orderRepository;
    private final OrderTaskExecRepository execRepository;
    private final OrderStatusLogRepository statusLogRepository;
    private final NodeReservationService reservationService;
    private final CartStateService cartStateService;
    private final OpenRmfClient openRmfClient;
    private final Clock clock;

    @Transactional
    public OrderResponse cancel(String orderId, String reason) {
        Order order = orderRepository.findByIdForUpdate(orderId)
            .orElseThrow(() -> new BusinessException(ErrorCode.ORDER_NOT_FOUND, "orderId=" + orderId));
        if (order.getOrderStatus().isTerminal()) {
            throw new BusinessException(ErrorCode.ORDER_ALREADY_TERMINAL,
                "order=" + orderId + " status=" + order.getOrderStatus());
        }

        boolean preExecution = isPreExecution(order);

        // Call RMF cancel best-effort if dispatched
        if (order.getRmfOrderId() != null) {
            try {
                openRmfClient.cancelTask(order.getRmfOrderId(),
                    List.of("source=BACKEND", "backend_order_id=" + orderId, "reason=cancel"));
            } catch (Exception e) {
                log.warn("RMF cancel_task failed orderId={} rmfTaskId={}: {}",
                    orderId, order.getRmfOrderId(), e.getMessage());
            }
        }

        Instant now = clock.now();
        OrderStatus prev = order.getOrderStatus();
        order.markCancelled(now);
        execRepository.cancelOpenExecs(orderId);

        if (preExecution) {
            reservationService.releaseAll(orderId, now);
            if (order.getCartId() != null) {
                cartStateService.revertReservation(order.getCartId(), order.getOrderType());
            }
        } else {
            log.info("Post-execution cancel: reservations and cart kept for cleanup orderId={}", orderId);
        }

        statusLogRepository.save(OrderStatusLog.builder()
            .orderId(orderId)
            .prevStatus(prev.name())
            .newStatus(OrderStatus.CANCELLED.name())
            .changedBy("OPERATOR")
            .reason(reason != null ? reason : (preExecution ? "pre-execution cancel" : "post-execution cancel"))
            .build());

        return OrderResponse.from(order);
    }

    private boolean isPreExecution(Order order) {
        if (order.getOrderStatus() == OrderStatus.CREATED) return true;
        if (order.getOrderStatus() == OrderStatus.DISPATCHED) {
            // PICK exec 가 PENDING 이면 pre
            return execRepository.findByOrderIdAndPhaseRole(order.getOrderId(), PhaseRole.PICK_ACTION)
                .map(e -> e.getTaskStatus() == TaskStatus.PENDING)
                .orElse(true);
        }
        // IN_PROGRESS
        OrderTaskExec pick = execRepository.findByOrderIdAndPhaseRole(order.getOrderId(),
            PhaseRole.PICK_ACTION).orElse(null);
        if (pick == null) return true;
        return pick.getTaskStatus() == TaskStatus.PENDING;
    }
}
