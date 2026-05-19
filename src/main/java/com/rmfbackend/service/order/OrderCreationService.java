package com.rmfbackend.service.order;

import com.rmfbackend.api.order.dto.OrderResponse;
import com.rmfbackend.domain.entity.Cart;
import com.rmfbackend.domain.entity.Node;
import com.rmfbackend.domain.entity.NodeReservation;
import com.rmfbackend.domain.entity.Order;
import com.rmfbackend.domain.entity.OrderStatusLog;
import com.rmfbackend.domain.entity.OrderTaskExec;
import com.rmfbackend.domain.enums.CartLocationStatus;
import com.rmfbackend.domain.enums.CartStatus;
import com.rmfbackend.domain.enums.OrderStatus;
import com.rmfbackend.domain.enums.OrderType;
import com.rmfbackend.domain.enums.ReservationStatus;
import com.rmfbackend.domain.enums.ReservationType;
import com.rmfbackend.domain.enums.TaskStatus;
import com.rmfbackend.exception.BusinessException;
import com.rmfbackend.exception.ErrorCode;
import com.rmfbackend.repository.CartRepository;
import com.rmfbackend.repository.NodeRepository;
import com.rmfbackend.repository.NodeReservationRepository;
import com.rmfbackend.repository.OrderRepository;
import com.rmfbackend.repository.OrderStatusLogRepository;
import com.rmfbackend.repository.OrderTaskExecRepository;
import com.rmfbackend.service.order.OrderTemplateService.TemplateTask;
import com.rmfbackend.service.reservation.NodeReservationService;
import com.rmfbackend.support.Clock;
import com.rmfbackend.support.IdGenerator;
import com.rmfbackend.support.JsonUtil;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class OrderCreationService {

    private final OrderRepository orderRepository;
    private final OrderTaskExecRepository taskExecRepository;
    private final CartRepository cartRepository;
    private final NodeRepository nodeRepository;
    private final NodeReservationRepository reservationRepository;
    private final OrderStatusLogRepository statusLogRepository;
    private final OrderTemplateService templateService;
    private final NodeReservationService reservationService;
    private final IdGenerator idGenerator;
    private final Clock clock;
    private final JsonUtil jsonUtil;

    @Value("${order.creation.assert-node-state:false}")
    private boolean assertNodeState;

    @Transactional
    public OrderResponse create(OrderCreationCommand cmd) {
        Cart cart = cartRepository.findByIdForUpdate(cmd.cartId())
            .orElseThrow(() -> new BusinessException(ErrorCode.CART_NOT_FOUND,
                "cart=" + cmd.cartId()));
        Node pickNode = nodeRepository.findByIdForUpdate(cmd.pickNodeId())
            .orElseThrow(() -> new BusinessException(ErrorCode.NODE_NOT_FOUND,
                "pickNode=" + cmd.pickNodeId()));
        Node dropNode = nodeRepository.findByIdForUpdate(cmd.dropNodeId())
            .orElseThrow(() -> new BusinessException(ErrorCode.NODE_NOT_FOUND,
                "dropNode=" + cmd.dropNodeId()));

        verifyCart(cart, cmd);
        if (assertNodeState) {
            verifyNodeStates(pickNode, dropNode);
        }
        verifyNoActiveReservations(cmd.pickNodeId(), cmd.dropNodeId());

        Instant now = clock.now();
        String orderId = idGenerator.orderId();

        Order order = orderRepository.save(Order.builder()
            .orderId(orderId)
            .orderType(cmd.orderType())
            .orderStatus(OrderStatus.CREATED)
            .requesterType(cmd.requesterType())
            .priority(cmd.priority())
            .cartId(cmd.cartId())
            .pickNodeId(cmd.pickNodeId())
            .dropNodeId(cmd.dropNodeId())
            .metadataJson(jsonUtil.toJson(cmd.metadata()))
            .build());

        List<TemplateTask> templateTasks = templateService.loadTemplate(cmd.orderType());
        for (TemplateTask t : templateTasks) {
            String nodeId = switch (t.nodeRole()) {
                case PICK_NODE -> cmd.pickNodeId();
                case DROP_NODE -> cmd.dropNodeId();
                default -> null;
            };
            taskExecRepository.save(OrderTaskExec.builder()
                .execId(idGenerator.execId())
                .templateTaskId(t.templateTaskId())
                .orderId(orderId)
                .taskSeq(t.taskSeq())
                .taskType(t.taskType())
                .phaseRole(t.phaseRole())
                .nodeRole(t.nodeRole())
                .resourceEffect(t.resourceEffect())
                .nodeId(nodeId)
                .cartId(cmd.cartId())
                .taskStatus(TaskStatus.PENDING)
                .build());
        }

        reservationService.reserve(orderId, cmd.pickNodeId(), ReservationType.PICK, cmd.cartId(), now);
        reservationService.reserve(orderId, cmd.dropNodeId(), ReservationType.DROP, cmd.cartId(), now);

        cart.reserve(orderId);

        statusLogRepository.save(OrderStatusLog.builder()
            .orderId(orderId)
            .prevStatus(null)
            .newStatus(OrderStatus.CREATED.name())
            .changedBy(cmd.requesterType().name())
            .reason("order created")
            .build());

        log.info("Order created orderId={} type={} cart={}", orderId, cmd.orderType(), cmd.cartId());
        return OrderResponse.from(order);
    }

    private void verifyCart(Cart cart, OrderCreationCommand cmd) {
        CartStatus expected = (cmd.orderType() == OrderType.CART_DELIVERY)
            ? CartStatus.IDLE : CartStatus.IN_USE;
        if (cart.getStatus() != expected) {
            throw new BusinessException(ErrorCode.CART_NOT_AVAILABLE,
                "cart=" + cart.getCartId() + " status=" + cart.getStatus() + " expected=" + expected);
        }
        if (cart.getLocationStatus() != CartLocationStatus.NODE_MAPPED) {
            throw new BusinessException(ErrorCode.CART_NOT_AVAILABLE,
                "cart=" + cart.getCartId() + " location_status=" + cart.getLocationStatus());
        }
        if (cart.getCurrentNodeId() == null || !cart.getCurrentNodeId().equals(cmd.pickNodeId())) {
            throw new BusinessException(ErrorCode.CART_NOT_AT_PICK_NODE,
                "cart=" + cart.getCartId() + " currentNodeId=" + cart.getCurrentNodeId()
                + " expected pickNodeId=" + cmd.pickNodeId());
        }
    }

    private void verifyNodeStates(Node pick, Node drop) {
        // v4.5 §13.1: node_state 변경/검증 분리 원칙. assert-node-state=true 인 운영 모드에서만 호출됨.
        if (pick.getNodeState() == null) {
            throw new BusinessException(ErrorCode.NODE_STATE_INVALID, "pick node_state null");
        }
        if (drop.getNodeState() == null) {
            throw new BusinessException(ErrorCode.NODE_STATE_INVALID, "drop node_state null");
        }
    }

    private void verifyNoActiveReservations(String pickNodeId, String dropNodeId) {
        if (reservationRepository.countActive(pickNodeId, ReservationType.PICK) > 0) {
            throw new BusinessException(ErrorCode.NODE_ALREADY_RESERVED, "pick node=" + pickNodeId);
        }
        if (reservationRepository.countActive(dropNodeId, ReservationType.DROP) > 0) {
            throw new BusinessException(ErrorCode.NODE_ALREADY_RESERVED, "drop node=" + dropNodeId);
        }
    }
}
