package com.rmfbackend.service.order;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rmfbackend.AbstractMysqlContainerTest;
import com.rmfbackend.api.order.dto.OrderResponse;
import com.rmfbackend.domain.entity.Cart;
import com.rmfbackend.domain.entity.Node;
import com.rmfbackend.domain.enums.CartLocationStatus;
import com.rmfbackend.domain.enums.CartStatus;
import com.rmfbackend.domain.enums.NodeState;
import com.rmfbackend.domain.enums.OrderStatus;
import com.rmfbackend.domain.enums.OrderType;
import com.rmfbackend.domain.enums.PhaseRole;
import com.rmfbackend.domain.enums.RequesterType;
import com.rmfbackend.domain.enums.ReservationStatus;
import com.rmfbackend.domain.enums.ReservationType;
import com.rmfbackend.domain.enums.TaskStatus;
import com.rmfbackend.domain.enums.TaskType;
import com.rmfbackend.exception.BusinessException;
import com.rmfbackend.exception.ErrorCode;
import com.rmfbackend.repository.CartRepository;
import com.rmfbackend.repository.NodeRepository;
import com.rmfbackend.repository.NodeReservationRepository;
import com.rmfbackend.repository.OrderRepository;
import com.rmfbackend.repository.OrderTaskExecRepository;
import java.util.List;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class OrderCreationServiceIT extends AbstractMysqlContainerTest {

    @Autowired OrderCreationService creationService;
    @Autowired CartRepository cartRepository;
    @Autowired NodeRepository nodeRepository;
    @Autowired NodeReservationRepository reservationRepository;
    @Autowired OrderRepository orderRepository;
    @Autowired OrderTaskExecRepository taskExecRepository;

    @BeforeEach
    void seedFreshNodes() {
        // Each test creates its own data with unique IDs to avoid cross-pollution
    }

    @Test
    void cartDeliveryHappyPath_createsOrder_4Exec_2Reservations_cartReserved() {
        Node pick = nodeRepository.save(Node.builder()
            .nodeId("N-D-PICK").nodeType("PICKDROP").nodeState(NodeState.INUSE).enabled(true).build());
        Node drop = nodeRepository.save(Node.builder()
            .nodeId("N-D-DROP").nodeType("PICKDROP").nodeState(NodeState.USABLE).enabled(true).build());
        Cart cart = cartRepository.save(Cart.builder()
            .cartId("C-D-1").status(CartStatus.IDLE).locationStatus(CartLocationStatus.NODE_MAPPED)
            .currentNodeId(pick.getNodeId()).build());

        OrderResponse resp = creationService.create(new OrderCreationCommand(
            OrderType.CART_DELIVERY, cart.getCartId(), pick.getNodeId(), drop.getNodeId(),
            RequesterType.OPERATOR, 5, null));

        assertThat(resp.orderStatus()).isEqualTo(OrderStatus.CREATED);
        assertThat(resp.orderType()).isEqualTo(OrderType.CART_DELIVERY);
        assertThat(resp.cartId()).isEqualTo(cart.getCartId());

        // 2 exec rows in PICK / DROP order (2-phase compose)
        var execs = taskExecRepository.findByOrderIdOrderByTaskSeqAsc(resp.orderId());
        assertThat(execs).hasSize(2);
        assertThat(execs).extracting("taskSeq", "taskType", "phaseRole", "nodeId", "taskStatus")
            .containsExactly(
                org.assertj.core.groups.Tuple.tuple(1, TaskType.PICK, PhaseRole.PICK_ACTION, pick.getNodeId(), TaskStatus.PENDING),
                org.assertj.core.groups.Tuple.tuple(2, TaskType.DROP, PhaseRole.DROP_ACTION, drop.getNodeId(), TaskStatus.PENDING));

        // 2 ACTIVE reservations
        var reservations = reservationRepository.findByOrderIdAndStatus(resp.orderId(), ReservationStatus.ACTIVE);
        assertThat(reservations).hasSize(2);
        assertThat(reservationRepository.countActive(pick.getNodeId(), ReservationType.PICK)).isEqualTo(1);
        assertThat(reservationRepository.countActive(drop.getNodeId(), ReservationType.DROP)).isEqualTo(1);

        // Cart reserved
        Cart reloaded = cartRepository.findById(cart.getCartId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(CartStatus.RESERVED);
        assertThat(reloaded.getCurrentOrderId()).isEqualTo(resp.orderId());

        // node_state untouched
        assertThat(nodeRepository.findById(pick.getNodeId()).orElseThrow().getNodeState())
            .isEqualTo(NodeState.INUSE);
        assertThat(nodeRepository.findById(drop.getNodeId()).orElseThrow().getNodeState())
            .isEqualTo(NodeState.USABLE);
    }

    @Test
    void cartReturnHappyPath_requiresCartInUse() {
        Node pick = nodeRepository.save(Node.builder()
            .nodeId("N-R-PICK").nodeType("PICKDROP").nodeState(NodeState.INUSE).enabled(true).build());
        Node drop = nodeRepository.save(Node.builder()
            .nodeId("N-R-DROP").nodeType("PICKDROP").nodeState(NodeState.USABLE).enabled(true).build());
        Cart cart = cartRepository.save(Cart.builder()
            .cartId("C-R-1").status(CartStatus.IN_USE).locationStatus(CartLocationStatus.NODE_MAPPED)
            .currentNodeId(pick.getNodeId()).build());

        OrderResponse resp = creationService.create(new OrderCreationCommand(
            OrderType.CART_RETURN, cart.getCartId(), pick.getNodeId(), drop.getNodeId(),
            RequesterType.SYSTEM, null, null));

        assertThat(resp.orderType()).isEqualTo(OrderType.CART_RETURN);
        Cart reloaded = cartRepository.findById(cart.getCartId()).orElseThrow();
        assertThat(reloaded.getStatus()).isEqualTo(CartStatus.RESERVED);
    }

    @Test
    void rejectsCreateWhenCartNotIdle_forDelivery() {
        Node pick = nodeRepository.save(Node.builder()
            .nodeId("N-F1-PICK").nodeType("PICKDROP").nodeState(NodeState.INUSE).enabled(true).build());
        Node drop = nodeRepository.save(Node.builder()
            .nodeId("N-F1-DROP").nodeType("PICKDROP").nodeState(NodeState.USABLE).enabled(true).build());
        Cart cart = cartRepository.save(Cart.builder()
            .cartId("C-F1").status(CartStatus.IN_USE).locationStatus(CartLocationStatus.NODE_MAPPED)
            .currentNodeId(pick.getNodeId()).build());

        assertThatThrownBy(() -> creationService.create(new OrderCreationCommand(
                OrderType.CART_DELIVERY, cart.getCartId(), pick.getNodeId(), drop.getNodeId(),
                RequesterType.OPERATOR, null, null)))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getErrorCode())
            .isEqualTo(ErrorCode.CART_NOT_AVAILABLE);
    }

    @Test
    void rejectsCreateWhenPickNodeAlreadyReserved() {
        Node pick = nodeRepository.save(Node.builder()
            .nodeId("N-F2-PICK").nodeType("PICKDROP").nodeState(NodeState.INUSE).enabled(true).build());
        Node drop = nodeRepository.save(Node.builder()
            .nodeId("N-F2-DROP").nodeType("PICKDROP").nodeState(NodeState.USABLE).enabled(true).build());
        Cart cart1 = cartRepository.save(Cart.builder()
            .cartId("C-F2-A").status(CartStatus.IDLE).locationStatus(CartLocationStatus.NODE_MAPPED)
            .currentNodeId(pick.getNodeId()).build());
        Cart cart2 = cartRepository.save(Cart.builder()
            .cartId("C-F2-B").status(CartStatus.IDLE).locationStatus(CartLocationStatus.NODE_MAPPED)
            .currentNodeId(pick.getNodeId()).build());

        // First create succeeds
        creationService.create(new OrderCreationCommand(
            OrderType.CART_DELIVERY, cart1.getCartId(), pick.getNodeId(), drop.getNodeId(),
            RequesterType.OPERATOR, null, null));

        // Second create on same pick node must fail
        assertThatThrownBy(() -> creationService.create(new OrderCreationCommand(
                OrderType.CART_DELIVERY, cart2.getCartId(), pick.getNodeId(), drop.getNodeId(),
                RequesterType.OPERATOR, null, null)))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getErrorCode())
            .isEqualTo(ErrorCode.NODE_ALREADY_RESERVED);
    }

    @Test
    void rejectsCreateWhenCartNotAtPickNode() {
        Node pick = nodeRepository.save(Node.builder()
            .nodeId("N-F3-PICK").nodeType("PICKDROP").nodeState(NodeState.USABLE).enabled(true).build());
        Node other = nodeRepository.save(Node.builder()
            .nodeId("N-F3-OTHER").nodeType("PICKDROP").nodeState(NodeState.INUSE).enabled(true).build());
        Node drop = nodeRepository.save(Node.builder()
            .nodeId("N-F3-DROP").nodeType("PICKDROP").nodeState(NodeState.USABLE).enabled(true).build());
        Cart cart = cartRepository.save(Cart.builder()
            .cartId("C-F3").status(CartStatus.IDLE).locationStatus(CartLocationStatus.NODE_MAPPED)
            .currentNodeId(other.getNodeId()).build());

        assertThatThrownBy(() -> creationService.create(new OrderCreationCommand(
                OrderType.CART_DELIVERY, cart.getCartId(), pick.getNodeId(), drop.getNodeId(),
                RequesterType.OPERATOR, null, null)))
            .isInstanceOf(BusinessException.class)
            .extracting(e -> ((BusinessException) e).getErrorCode())
            .isEqualTo(ErrorCode.CART_NOT_AT_PICK_NODE);
    }
}
