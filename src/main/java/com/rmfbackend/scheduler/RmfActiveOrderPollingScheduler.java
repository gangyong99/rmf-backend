package com.rmfbackend.scheduler;

import com.rmfbackend.domain.entity.Order;
import com.rmfbackend.service.phase.ActiveOrderPollingService;
import com.rmfbackend.service.phase.PhaseNormalizer.TransitionEvent;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class RmfActiveOrderPollingScheduler {

    private final ActiveOrderPollingService pollingService;

    @Scheduled(fixedDelayString = "${rmf.poll.active-interval-ms:1500}")
    public void pollActiveOrders() {
        List<Order> active = pollingService.findActiveOrdersWithRmf();
        if (active.isEmpty()) return;
        log.debug("Polling {} active orders", active.size());
        for (Order order : active) {
            try {
                List<TransitionEvent> events = pollingService.pollOne(order);
                if (!events.isEmpty()) {
                    pollingService.handleTransitions(events);
                }
            } catch (Exception e) {
                log.warn("Active poll failure orderId={}: {}", order.getOrderId(), e.getMessage());
            }
        }
    }
}
