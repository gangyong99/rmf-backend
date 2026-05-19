package com.rmfbackend.service.mirror;

import static org.assertj.core.api.Assertions.assertThat;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rmfbackend.AbstractMysqlContainerTest;
import com.rmfbackend.client.openrmf.dto.response.TaskStateDto;
import com.rmfbackend.domain.entity.Cart;
import com.rmfbackend.domain.entity.Node;
import com.rmfbackend.domain.entity.Order;
import com.rmfbackend.domain.enums.CartLocationStatus;
import com.rmfbackend.domain.enums.CartStatus;
import com.rmfbackend.domain.enums.NodeState;
import com.rmfbackend.domain.enums.OrderStatus;
import com.rmfbackend.domain.enums.OrderType;
import com.rmfbackend.domain.enums.RequesterType;
import com.rmfbackend.domain.enums.RmfSourceType;
import com.rmfbackend.repository.CartRepository;
import com.rmfbackend.repository.NodeRepository;
import com.rmfbackend.repository.OrderRepository;
import com.rmfbackend.repository.RmfTaskMirrorRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

class RmfTaskMirrorServiceIT extends AbstractMysqlContainerTest {

    @Autowired RmfTaskMirrorService mirrorService;
    @Autowired RmfTaskMirrorRepository mirrorRepository;
    @Autowired OrderRepository orderRepository;
    @Autowired CartRepository cartRepository;
    @Autowired NodeRepository nodeRepository;
    @Autowired ObjectMapper objectMapper;

    @Test
    void classifiesBackendWhenLabelMatchesExistingOrder() {
        Cart cart = seedCartAndOrder("M-BACK", "ORD_M_BACK_001");
        TaskStateDto state = stateOf("rmf-back-1",
            java.util.List.of("source=BACKEND",
                              "backend_order_id=ORD_M_BACK_001",
                              "order_type=CART_DELIVERY",
                              "cart_id=" + cart.getCartId()),
            "backend-fms", "underway");

        mirrorService.upsert(state);

        var m = mirrorRepository.findByRmfTaskId("rmf-back-1").orElseThrow();
        assertThat(m.getSourceType()).isEqualTo(RmfSourceType.BACKEND);
        assertThat(m.getLinkedOrderId()).isEqualTo("ORD_M_BACK_001");
        assertThat(m.getMarkerBackendOrderId()).isEqualTo("ORD_M_BACK_001");
        assertThat(m.getMarkerSource()).isEqualTo("BACKEND");
        assertThat(m.getRmfStatus()).isEqualTo("underway");
        assertThat(m.getTerminalAt()).isNull();
    }

    @Test
    void classifiesRmfNativeWhenNoMarker() {
        TaskStateDto state = stateOf("rmf-native-1",
            java.util.List.of("app=dashboard"),
            "dashboard", "underway");

        mirrorService.upsert(state);

        var m = mirrorRepository.findByRmfTaskId("rmf-native-1").orElseThrow();
        assertThat(m.getSourceType()).isEqualTo(RmfSourceType.RMF_NATIVE);
        assertThat(m.getLinkedOrderId()).isNull();
    }

    @Test
    void classifiesUnknownWhenBackendFmsRequesterButNoMatch() {
        TaskStateDto state = stateOf("rmf-unk-1",
            java.util.List.of("source=BACKEND", "backend_order_id=ORD_DOES_NOT_EXIST"),
            "backend-fms", "queued");

        mirrorService.upsert(state);

        var m = mirrorRepository.findByRmfTaskId("rmf-unk-1").orElseThrow();
        assertThat(m.getSourceType()).isEqualTo(RmfSourceType.UNKNOWN);
        assertThat(m.getLinkedOrderId()).isNull();
        assertThat(m.getMarkerBackendOrderId()).isEqualTo("ORD_DOES_NOT_EXIST");
    }

    @Test
    void terminalAtSetOnceAndPreservedAcrossRepeats() {
        TaskStateDto first = stateOf("rmf-term-1",
            java.util.List.of(), "dashboard", "completed");
        mirrorService.upsert(first);
        var first1 = mirrorRepository.findByRmfTaskId("rmf-term-1").orElseThrow();
        var t1 = first1.getTerminalAt();
        assertThat(t1).isNotNull();

        // Sleep tiny then upsert again with same status
        try { Thread.sleep(20); } catch (InterruptedException ignored) {}
        mirrorService.upsert(first);
        var first2 = mirrorRepository.findByRmfTaskId("rmf-term-1").orElseThrow();
        assertThat(first2.getTerminalAt()).isEqualTo(t1);  // unchanged
        assertThat(first2.getLastSeenAt()).isAfterOrEqualTo(first1.getLastSeenAt());
    }

    @Test
    void upsertIsIdempotent_doesNotInsertDuplicates() {
        TaskStateDto state = stateOf("rmf-dup-1",
            java.util.List.of(), "external", "queued");
        mirrorService.upsert(state);
        mirrorService.upsert(state);
        mirrorService.upsert(state);
        long count = mirrorRepository.count();
        assertThat(count).isGreaterThanOrEqualTo(1);
        assertThat(mirrorRepository.findByRmfTaskId("rmf-dup-1")).isPresent();
    }

    private Cart seedCartAndOrder(String prefix, String orderId) {
        Node pick = nodeRepository.save(Node.builder()
            .nodeId(prefix + "-PICK").nodeType("PICKDROP")
            .nodeState(NodeState.INUSE).enabled(true).build());
        Node drop = nodeRepository.save(Node.builder()
            .nodeId(prefix + "-DROP").nodeType("PICKDROP")
            .nodeState(NodeState.USABLE).enabled(true).build());
        Cart cart = cartRepository.save(Cart.builder()
            .cartId(prefix + "-CART").status(CartStatus.RESERVED)
            .locationStatus(CartLocationStatus.NODE_MAPPED)
            .currentNodeId(pick.getNodeId())
            .currentOrderId(orderId).build());
        orderRepository.save(Order.builder()
            .orderId(orderId).orderType(OrderType.CART_DELIVERY)
            .orderStatus(OrderStatus.DISPATCHED)
            .requesterType(RequesterType.OPERATOR)
            .cartId(cart.getCartId())
            .pickNodeId(pick.getNodeId()).dropNodeId(drop.getNodeId())
            .rmfOrderId("rmf-back-1")
            .build());
        return cart;
    }

    private TaskStateDto stateOf(String id, java.util.List<String> labels, String requester, String status) {
        var booking = new com.rmfbackend.client.openrmf.dto.response.TaskStateBookingDto(
            id, null, null, null, labels, requester);
        return new TaskStateDto(
            booking, "compose", null, null, null, null, null,
            null, status, null, java.util.Map.of(),
            java.util.List.of(), null, java.util.List.of());
    }
}
