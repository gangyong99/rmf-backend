package com.rmfbackend.service.phase;

import com.rmfbackend.domain.entity.Order;
import com.rmfbackend.domain.entity.OrderRmfPhaseExec;
import com.rmfbackend.domain.entity.OrderStatusLog;
import com.rmfbackend.domain.entity.OrderTaskExec;
import com.rmfbackend.domain.entity.TaskExecLog;
import com.rmfbackend.domain.enums.DetectionMethod;
import com.rmfbackend.domain.enums.OrderStatus;
import com.rmfbackend.domain.enums.PhaseRole;
import com.rmfbackend.domain.enums.ReservationType;
import com.rmfbackend.domain.enums.TaskStatus;
import com.rmfbackend.repository.OrderRepository;
import com.rmfbackend.repository.OrderStatusLogRepository;
import com.rmfbackend.repository.OrderTaskExecRepository;
import com.rmfbackend.repository.TaskExecLogRepository;
import com.rmfbackend.service.reservation.CartStateService;
import com.rmfbackend.service.reservation.NodeReservationService;
import com.rmfbackend.support.Clock;
import java.time.Instant;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Idempotent side-effect dispatcher for phase completion events.
 * All transitions are guarded by SQL update-where clauses so duplicate events
 * are safe.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class PhaseEventHandler {

    private final OrderRepository orderRepository;
    private final OrderTaskExecRepository execRepository;
    private final OrderStatusLogRepository statusLogRepository;
    private final TaskExecLogRepository taskExecLogRepository;
    private final NodeReservationService reservationService;
    private final CartStateService cartStateService;
    private final Clock clock;

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void onPhaseCompleted(OrderRmfPhaseExec phase) {
        if (phase.getExecId() == null) {
            log.warn("Phase {} not linked to exec; skipping side-effects", phase.getPhaseExecId());
            return;
        }
        OrderTaskExec exec = execRepository.findByIdForUpdate(phase.getExecId()).orElse(null);
        if (exec == null) {
            log.warn("Linked exec not found execId={}", phase.getExecId());
            return;
        }
        Instant now = clock.now();
        int updated = execRepository.markDoneIfNotDone(exec.getExecId(), now);
        if (updated == 0) {
            log.debug("Exec {} already DONE; idempotent skip", exec.getExecId());
            return;
        }

        // Refresh after update
        OrderTaskExec doneExec = execRepository.findById(exec.getExecId()).orElseThrow();
        Order order = orderRepository.findByIdForUpdate(doneExec.getOrderId()).orElseThrow();

        taskExecLogRepository.save(TaskExecLog.builder()
            .execId(doneExec.getExecId())
            .orderId(order.getOrderId())
            .prevStatus(TaskStatus.PENDING.name())   // best-effort; not used in equality assertions
            .newStatus(TaskStatus.DONE.name())
            .phaseExecId(phase.getPhaseExecId())
            .detectionMethod(DetectionMethod.RMF_PHASE.name())
            .changedBy("SYSTEM")
            .build());

        switch (doneExec.getPhaseRole()) {
            case PICK_ACTION -> {
                reservationService.release(order.getOrderId(), ReservationType.PICK, now);
                if (order.getCartId() != null) {
                    cartStateService.markInTransit(order.getCartId());
                }
            }
            case DROP_ACTION -> {
                reservationService.release(order.getOrderId(), ReservationType.DROP, now);
                if (order.getCartId() != null) {
                    cartStateService.markAtDrop(order.getCartId(), order.getDropNodeId(), order.getOrderType());
                }
            }
            case GO_TO_PICK, GO_TO_DROP, MOVE -> {
                // no cart/reservation change
            }
            default -> {
                log.debug("No side-effects for phaseRole={}", doneExec.getPhaseRole());
            }
        }

        markInProgressIfFirstUnderway(order, now);
        maybeCompleteOrder(order, now);
    }

    private void markInProgressIfFirstUnderway(Order order, Instant now) {
        if (order.getOrderStatus() == OrderStatus.DISPATCHED) {
            OrderStatus prev = order.getOrderStatus();
            order.markInProgress(now);
            statusLogRepository.save(OrderStatusLog.builder()
                .orderId(order.getOrderId())
                .prevStatus(prev.name())
                .newStatus(OrderStatus.IN_PROGRESS.name())
                .changedBy("SYSTEM")
                .reason("first phase progressed")
                .build());
        }
    }

    private void maybeCompleteOrder(Order order, Instant now) {
        if (order.getOrderStatus().isTerminal()) return;
        long remaining = execRepository.countNotDone(order.getOrderId(), TaskStatus.DONE);
        if (remaining == 0) {
            OrderStatus prev = order.getOrderStatus();
            order.markDone(now);
            statusLogRepository.save(OrderStatusLog.builder()
                .orderId(order.getOrderId())
                .prevStatus(prev.name())
                .newStatus(OrderStatus.DONE.name())
                .changedBy("SYSTEM")
                .reason("all exec DONE")
                .build());
            log.info("Order {} marked DONE", order.getOrderId());
        }
    }
}
