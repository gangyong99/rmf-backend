package com.rmfbackend.service.phase;

import com.rmfbackend.client.openrmf.OpenRmfClient;
import com.rmfbackend.client.openrmf.dto.response.TaskStateDto;
import com.rmfbackend.domain.entity.Order;
import com.rmfbackend.domain.enums.OrderStatus;
import com.rmfbackend.repository.OrderRepository;
import com.rmfbackend.service.mirror.RmfTaskMirrorService;
import com.rmfbackend.service.phase.PhaseNormalizer.TransitionEvent;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ActiveOrderPollingService {

    private static final List<OrderStatus> ACTIVE_STATUSES =
        List.of(OrderStatus.CREATED, OrderStatus.DISPATCHED, OrderStatus.IN_PROGRESS);

    private final OrderRepository orderRepository;
    private final OpenRmfClient openRmfClient;
    private final RmfTaskMirrorService mirrorService;
    private final PhaseNormalizer normalizer;
    private final PhaseEventHandler eventHandler;

    public List<Order> findActiveOrdersWithRmf() {
        return orderRepository.findActiveOrders(ACTIVE_STATUSES);
    }

    /**
     * Process one order in its own short transaction.
     * Each phase-completed event is then dispatched outside this transaction
     * so its REQUIRES_NEW side-effects are isolated.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public List<TransitionEvent> pollOne(Order order) {
        if (order.getRmfOrderId() == null || order.getOrderStatus().isTerminal()) {
            return List.of();
        }
        TaskStateDto state;
        try {
            state = openRmfClient.getTaskState(order.getRmfOrderId());
        } catch (Exception e) {
            log.warn("getTaskState failed for orderId={} rmfTaskId={}: {}",
                order.getOrderId(), order.getRmfOrderId(), e.getMessage());
            return List.of();
        }
        if (state == null) return List.of();

        mirrorService.upsert(state);
        return normalizer.normalize(order, state);
    }

    public void handleTransitions(List<TransitionEvent> events) {
        for (TransitionEvent e : events) {
            try {
                eventHandler.onPhaseCompleted(e.phase());
            } catch (Exception ex) {
                log.warn("phase event handler failure phaseExecId={}: {}",
                    e.phase().getPhaseExecId(), ex.getMessage());
            }
        }
    }
}
