package com.rmfbackend.service.order;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.containing;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.postRequestedFor;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.rmfbackend.AbstractMysqlContainerTest;
import com.rmfbackend.api.order.dto.OrderResponse;
import com.rmfbackend.domain.entity.Cart;
import com.rmfbackend.domain.entity.Node;
import com.rmfbackend.domain.entity.Robot;
import com.rmfbackend.domain.enums.CartLocationStatus;
import com.rmfbackend.domain.enums.CartStatus;
import com.rmfbackend.domain.enums.NodeState;
import com.rmfbackend.domain.enums.OrderStatus;
import com.rmfbackend.domain.enums.OrderType;
import com.rmfbackend.domain.enums.RequesterType;
import com.rmfbackend.domain.enums.ReservationStatus;
import com.rmfbackend.exception.RmfClientException;
import com.rmfbackend.repository.CartRepository;
import com.rmfbackend.repository.NodeRepository;
import com.rmfbackend.repository.NodeReservationRepository;
import com.rmfbackend.repository.OrderRepository;
import com.rmfbackend.repository.RobotRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

class OrderDispatchServiceIT extends AbstractMysqlContainerTest {

    static WireMockServer wm;

    @DynamicPropertySource
    static void rmfProps(DynamicPropertyRegistry r) {
        wm = new WireMockServer(0);
        wm.start();
        r.add("rmf.api.base-url", () -> "http://localhost:" + wm.port());
    }

    @Autowired OrderCreationService creationService;
    @Autowired OrderDispatchService dispatchService;
    @Autowired OrderRepository orderRepository;
    @Autowired CartRepository cartRepository;
    @Autowired NodeRepository nodeRepository;
    @Autowired NodeReservationRepository reservationRepository;
    @Autowired RobotRepository robotRepository;

    @BeforeEach
    void resetMock() {
        wm.resetAll();
    }

    @AfterEach
    void shutdown() {
        // wm shared across tests via static; reset only
    }

    @Test
    void dispatchSuccess_storesRmfOrderIdAndRobot_andIncludesSourceMarkerLabels() {
        seed("DS1", CartStatus.IDLE);
        robotRepository.save(Robot.builder()
            .robotId("R-001").robotName("R-001").fleetName("FleetA")
            .opStatus("IDLE").connStatus("ONLINE").isCharging(false).build());

        wm.stubFor(post(urlEqualTo("/tasks/dispatch_task"))
            .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody("""
                {
                  "success": true,
                  "state": {
                    "booking": {"id": "rmf-task-abc", "labels": ["source=BACKEND"]},
                    "category": "compose",
                    "status": "queued",
                    "dispatch": {"status": "dispatched",
                                  "assignment": {"fleet_name": "FleetA",
                                                 "expected_robot_name": "R-001"}}
                  }
                }
                """)));

        OrderResponse created = creationService.create(new OrderCreationCommand(
            OrderType.CART_DELIVERY, "DS1-CART", "DS1-PICK", "DS1-DROP",
            RequesterType.OPERATOR, null, null));

        OrderResponse dispatched = dispatchService.dispatch(created.orderId());

        assertThat(dispatched.orderStatus()).isEqualTo(OrderStatus.DISPATCHED);
        assertThat(dispatched.rmfOrderId()).isEqualTo("rmf-task-abc");
        assertThat(dispatched.robotId()).isEqualTo("R-001");

        wm.verify(postRequestedFor(urlEqualTo("/tasks/dispatch_task"))
            .withRequestBody(containing("\"type\":\"dispatch_task_request\""))
            .withRequestBody(containing("\"requester\":\"backend-fms\""))
            .withRequestBody(containing("\"category\":\"compose\""))
            .withRequestBody(containing("source=BACKEND"))
            .withRequestBody(containing("backend_order_id=" + created.orderId()))
            .withRequestBody(containing("order_type=CART_DELIVERY"))
            .withRequestBody(containing("cart_id=DS1-CART"))
            .withRequestBody(containing("\"category\":\"go_to_place\""))
            .withRequestBody(containing("\"waypoint\":\"DS1-PICK\""))
            .withRequestBody(containing("\"waypoint\":\"DS1-DROP\"")));
    }

    @Test
    void dispatchFailure_compensates_orderCancelled_reservationsReleased_cartIdle() {
        seed("DF1", CartStatus.IDLE);

        wm.stubFor(post(urlEqualTo("/tasks/dispatch_task"))
            .willReturn(aResponse()
                .withStatus(400)
                .withHeader("Content-Type", "application/json")
                .withBody("""
                    {
                      "success": false,
                      "errors": [{"code": 42, "category": "unassignable", "detail": "no robot"}]
                    }
                    """)));

        OrderResponse created = creationService.create(new OrderCreationCommand(
            OrderType.CART_DELIVERY, "DF1-CART", "DF1-PICK", "DF1-DROP",
            RequesterType.OPERATOR, null, null));

        assertThatThrownBy(() -> dispatchService.dispatch(created.orderId()))
            .isInstanceOf(RmfClientException.class);

        var reloaded = orderRepository.findById(created.orderId()).orElseThrow();
        assertThat(reloaded.getOrderStatus()).isEqualTo(OrderStatus.CANCELLED);
        assertThat(reloaded.getCancelledAt()).isNotNull();

        var active = reservationRepository.findByOrderIdAndStatus(
            created.orderId(), ReservationStatus.ACTIVE);
        assertThat(active).isEmpty();

        var cart = cartRepository.findById("DF1-CART").orElseThrow();
        assertThat(cart.getStatus()).isEqualTo(CartStatus.IDLE);
        assertThat(cart.getCurrentOrderId()).isNull();
    }

    private void seed(String prefix, CartStatus initialCart) {
        Node pick = nodeRepository.save(Node.builder()
            .nodeId(prefix + "-PICK").nodeType("PICKDROP")
            .nodeState(NodeState.INUSE).enabled(true).build());
        Node drop = nodeRepository.save(Node.builder()
            .nodeId(prefix + "-DROP").nodeType("PICKDROP")
            .nodeState(NodeState.USABLE).enabled(true).build());
        cartRepository.save(Cart.builder()
            .cartId(prefix + "-CART").status(initialCart)
            .locationStatus(CartLocationStatus.NODE_MAPPED)
            .currentNodeId(pick.getNodeId()).build());
    }
}
