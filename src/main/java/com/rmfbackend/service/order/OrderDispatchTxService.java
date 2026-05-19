package com.rmfbackend.service.order;

import com.rmfbackend.client.openrmf.dto.response.TaskDispatchResponseDto;
import com.rmfbackend.domain.entity.Order;
import com.rmfbackend.domain.entity.OrderStatusLog;
import com.rmfbackend.domain.enums.OrderStatus;
import com.rmfbackend.exception.BusinessException;
import com.rmfbackend.exception.ErrorCode;
import com.rmfbackend.repository.OrderRepository;
import com.rmfbackend.repository.OrderStatusLogRepository;
import com.rmfbackend.service.reservation.CartStateService;
import com.rmfbackend.service.reservation.NodeReservationService;
import com.rmfbackend.support.Clock;
import com.rmfbackend.support.JsonUtil;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Holds the @Transactional(REQUIRES_NEW) boundaries used by OrderDispatchService.
 * Separated so Spring's AOP proxy is honored on every call (no self-invocation).
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class OrderDispatchTxService {

    private final OrderRepository orderRepository;
    private final OrderStatusLogRepository statusLogRepository;
    private final NodeReservationService reservationService;
    private final CartStateService cartStateService;
    private final Clock clock;
    private final JsonUtil jsonUtil;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Order claimDispatch(String orderId) {
        Order order = orderRepository.findByIdForUpdate(orderId)
            .orElseThrow(() -> new BusinessException(ErrorCode.ORDER_NOT_FOUND, "orderId=" + orderId));
        if (order.getOrderStatus() != OrderStatus.CREATED) {
            throw new BusinessException(ErrorCode.ORDER_NOT_IN_CREATED_STATE,
                "order=" + orderId + " status=" + order.getOrderStatus());
        }
        order.markDispatched(clock.now());
        statusLogRepository.save(OrderStatusLog.builder()
            .orderId(orderId)
            .prevStatus(OrderStatus.CREATED.name())
            .newStatus(OrderStatus.DISPATCHED.name())
            .changedBy("SYSTEM")
            .reason("dispatch attempt")
            .build());
        return order;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public Order recordSuccess(String orderId, TaskDispatchResponseDto resp) {
        Order order = orderRepository.findByIdForUpdate(orderId).orElseThrow();
        String rmfTaskId = resp.state() != null && resp.state().booking() != null
            ? resp.state().booking().id() : null;
        String robot = resp.state() != null && resp.state().dispatch() != null
                && resp.state().dispatch().assignment() != null
            ? resp.state().dispatch().assignment().expectedRobotName() : null;
        order.recordRmfAssignment(rmfTaskId, robot);
        log.info("Dispatch success orderId={} rmfTaskId={} robot={}", orderId, rmfTaskId, robot);
        return order;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void compensate(String orderId, String reason, Object payload) {
        Instant now = clock.now();
        Order order = orderRepository.findByIdForUpdate(orderId).orElse(null);
        if (order == null) return;
        OrderStatus prev = order.getOrderStatus();
        if (prev.isTerminal()) {
            log.warn("Compensate skipped: order already terminal orderId={} status={}", orderId, prev);
            return;
        }
        order.markCancelled(now);
        reservationService.releaseAll(orderId, now);
        if (order.getCartId() != null) {
            cartStateService.revertReservation(order.getCartId(), order.getOrderType());
        }
        statusLogRepository.save(OrderStatusLog.builder()
            .orderId(orderId)
            .prevStatus(prev.name())
            .newStatus(OrderStatus.CANCELLED.name())
            .changedBy("SYSTEM")
            .reason(reason)
            .payloadJson(jsonUtil.toJson(payload))
            .build());
        log.warn("Compensated orderId={} prev={} reason={}", orderId, prev, reason);
    }
}
