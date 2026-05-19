package com.rmfbackend.repository;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rmfbackend.AbstractMysqlContainerTest;
import com.rmfbackend.domain.entity.Cart;
import com.rmfbackend.domain.entity.Node;
import com.rmfbackend.domain.entity.NodeReservation;
import com.rmfbackend.domain.entity.Order;
import com.rmfbackend.domain.enums.CartLocationStatus;
import com.rmfbackend.domain.enums.CartStatus;
import com.rmfbackend.domain.enums.NodeState;
import com.rmfbackend.domain.enums.OrderStatus;
import com.rmfbackend.domain.enums.OrderType;
import com.rmfbackend.domain.enums.RequesterType;
import com.rmfbackend.domain.enums.ReservationStatus;
import com.rmfbackend.domain.enums.ReservationType;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.transaction.annotation.Transactional;

@Transactional
class SchemaValidationTest extends AbstractMysqlContainerTest {

    @Autowired CartRepository cartRepository;
    @Autowired NodeRepository nodeRepository;
    @Autowired OrderRepository orderRepository;
    @Autowired NodeReservationRepository reservationRepository;
    @Autowired OrderTypeTemplateRepository templateRepository;

    @Test
    void flywaySeedsOrderTypeTemplates() {
        assertThat(templateRepository.findByOrderTypeOrderByTaskSeqAsc(OrderType.CART_DELIVERY))
            .extracting("taskSeq", "taskType")
            .containsExactly(
                org.assertj.core.groups.Tuple.tuple(1, com.rmfbackend.domain.enums.TaskType.PICK),
                org.assertj.core.groups.Tuple.tuple(2, com.rmfbackend.domain.enums.TaskType.DROP));
        assertThat(templateRepository.findByOrderTypeOrderByTaskSeqAsc(OrderType.CART_RETURN))
            .hasSize(2);
    }

    @Test
    void canPersistOrderWithCartAndNodes() {
        Node pick = nodeRepository.save(Node.builder()
            .nodeId("N-PICK-1").nodeType("PICKDROP").nodeState(NodeState.INUSE).enabled(true).build());
        Node drop = nodeRepository.save(Node.builder()
            .nodeId("N-DROP-1").nodeType("PICKDROP").nodeState(NodeState.USABLE).enabled(true).build());
        Cart cart = cartRepository.save(Cart.builder()
            .cartId("C-1").status(CartStatus.IDLE).locationStatus(CartLocationStatus.NODE_MAPPED)
            .currentNodeId(pick.getNodeId()).build());

        Order order = orderRepository.save(Order.builder()
            .orderId("ORD_test_1").orderType(OrderType.CART_DELIVERY).orderStatus(OrderStatus.CREATED)
            .requesterType(RequesterType.SYSTEM).cartId(cart.getCartId())
            .pickNodeId(pick.getNodeId()).dropNodeId(drop.getNodeId()).build());

        assertThat(orderRepository.findById(order.getOrderId())).isPresent();
    }

    @Test
    void reservationActiveUniqueConstraintRejectsDuplicate() {
        Node node = nodeRepository.save(Node.builder()
            .nodeId("N-UQ-1").nodeType("PICKDROP").nodeState(NodeState.USABLE).enabled(true).build());
        Cart cart = cartRepository.save(Cart.builder()
            .cartId("C-UQ-1").status(CartStatus.IDLE).locationStatus(CartLocationStatus.NODE_MAPPED)
            .currentNodeId(node.getNodeId()).build());
        Order order = orderRepository.save(Order.builder()
            .orderId("ORD_uq_1").orderType(OrderType.CART_DELIVERY).orderStatus(OrderStatus.CREATED)
            .requesterType(RequesterType.SYSTEM).cartId(cart.getCartId())
            .pickNodeId(node.getNodeId()).dropNodeId(node.getNodeId()).build());

        Instant now = Instant.now();
        reservationRepository.saveAndFlush(NodeReservation.builder()
            .reservationId("RSV_1").nodeId(node.getNodeId()).reservationType(ReservationType.PICK)
            .orderId(order.getOrderId()).cartId(cart.getCartId())
            .status(ReservationStatus.ACTIVE).reservedAt(now).build());

        assertThatThrownBy(() -> reservationRepository.saveAndFlush(NodeReservation.builder()
                .reservationId("RSV_2").nodeId(node.getNodeId()).reservationType(ReservationType.PICK)
                .orderId(order.getOrderId()).cartId(cart.getCartId())
                .status(ReservationStatus.ACTIVE).reservedAt(now).build()))
            .isInstanceOf(DataIntegrityViolationException.class);
    }
}
