package com.rmfbackend.api.order;

import com.rmfbackend.api.order.dto.CancelRequest;
import com.rmfbackend.api.order.dto.CleanupRequest;
import com.rmfbackend.api.order.dto.CreateCartDeliveryRequest;
import com.rmfbackend.api.order.dto.CreateCartReturnRequest;
import com.rmfbackend.api.order.dto.ManualReasonRequest;
import com.rmfbackend.api.order.dto.OrderResponse;
import com.rmfbackend.api.order.dto.OrderTaskExecResponse;
import com.rmfbackend.domain.enums.OrderType;
import com.rmfbackend.service.order.OrderCancelService;
import com.rmfbackend.service.order.OrderCleanupService;
import com.rmfbackend.service.order.OrderCreationCommand;
import com.rmfbackend.service.order.OrderCreationService;
import com.rmfbackend.service.order.OrderDispatchService;
import com.rmfbackend.service.order.OrderManualTransitionService;
import com.rmfbackend.service.order.OrderQueryService;
import jakarta.validation.Valid;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/orders")
@RequiredArgsConstructor
public class OrderController {

    private final OrderCreationService creationService;
    private final OrderDispatchService dispatchService;
    private final OrderCancelService cancelService;
    private final OrderManualTransitionService manualService;
    private final OrderCleanupService cleanupService;
    private final OrderQueryService queryService;

    @PostMapping("/cart-delivery")
    public OrderResponse createCartDelivery(@Valid @RequestBody CreateCartDeliveryRequest req) {
        OrderResponse created = creationService.create(new OrderCreationCommand(
            OrderType.CART_DELIVERY,
            req.cartId(), req.pickNodeId(), req.dropNodeId(),
            req.requesterType(), req.priority(), req.metadata()));
        if (req.isAutoDispatch()) {
            return dispatchService.dispatch(created.orderId());
        }
        return created;
    }

    @PostMapping("/cart-return")
    public OrderResponse createCartReturn(@Valid @RequestBody CreateCartReturnRequest req) {
        OrderResponse created = creationService.create(new OrderCreationCommand(
            OrderType.CART_RETURN,
            req.cartId(), req.pickNodeId(), req.dropNodeId(),
            req.requesterType(), req.priority(), req.metadata()));
        if (req.isAutoDispatch()) {
            return dispatchService.dispatch(created.orderId());
        }
        return created;
    }

    @PostMapping("/{orderId}/dispatch")
    public OrderResponse dispatch(@PathVariable String orderId) {
        return dispatchService.dispatch(orderId);
    }

    @PostMapping("/{orderId}/cancel")
    public OrderResponse cancel(@PathVariable String orderId, @RequestBody(required = false) CancelRequest req) {
        String reason = req == null ? null : req.reason();
        return cancelService.cancel(orderId, reason);
    }

    @PostMapping("/{orderId}/manual-complete")
    public OrderResponse manualComplete(@PathVariable String orderId,
                                        @Valid @RequestBody ManualReasonRequest req) {
        return manualService.manualComplete(orderId, req.reason());
    }

    @PostMapping("/{orderId}/manual-fail")
    public OrderResponse manualFail(@PathVariable String orderId,
                                    @Valid @RequestBody ManualReasonRequest req) {
        return manualService.manualFail(orderId, req.reason());
    }

    @PostMapping("/{orderId}/cleanup")
    public OrderResponse cleanup(@PathVariable String orderId,
                                 @RequestBody(required = false) CleanupRequest req) {
        return cleanupService.cleanup(orderId, req != null ? req : new CleanupRequest(null, null, false));
    }

    @GetMapping("/{orderId}")
    public OrderResponse get(@PathVariable String orderId) {
        return queryService.get(orderId);
    }

    @GetMapping("/{orderId}/tasks")
    public List<OrderTaskExecResponse> tasks(@PathVariable String orderId) {
        return queryService.tasks(orderId);
    }
}
