package com.rmfbackend.service.order;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.rmfbackend.AbstractMysqlContainerTest;
import com.rmfbackend.api.order.dto.CleanupRequest;
import com.rmfbackend.api.order.dto.OrderResponse;
import com.rmfbackend.domain.entity.Cart;
import com.rmfbackend.domain.entity.Node;
import com.rmfbackend.domain.entity.Robot;
import com.rmfbackend.domain.enums.CartLocationStatus;
import com.rmfbackend.domain.enums.CartStatus;
import com.rmfbackend.domain.enums.NodeState;
import com.rmfbackend.domain.enums.OrderStatus;
import com.rmfbackend.domain.enums.OrderType;
import com.rmfbackend.domain.enums.PhaseRole;
import com.rmfbackend.domain.enums.RequesterType;
import com.rmfbackend.domain.enums.ReservationStatus;
import com.rmfbackend.domain.enums.TaskStatus;
import com.rmfbackend.repository.CartRepository;
import com.rmfbackend.repository.NodeRepository;
import com.rmfbackend.repository.NodeReservationRepository;
import com.rmfbackend.repository.OrderRepository;
import com.rmfbackend.repository.OrderTaskExecRepository;
import com.rmfbackend.repository.RobotRepository;
import java.time.Instant;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

class OrderTerminationIT extends AbstractMysqlContainerTest {

    static WireMockServer wm;

    @DynamicPropertySource
    static void rmfProps(DynamicPropertyRegistry r) {
        wm = new WireMockServer(0);
        wm.start();
        r.add("rmf.api.base-url", () -> "http://localhost:" + wm.port());
    }

    @Autowired OrderCreationService creationService;
    @Autowired OrderDispatchService dispatchService;
    @Autowired OrderCancelService cancelService;
    @Autowired OrderManualTransitionService manualService;
    @Autowired OrderCleanupService cleanupService;
    @Autowired OrderRepository orderRepository;
    @Autowired OrderTaskExecRepository execRepository;
    @Autowired CartRepository cartRepository;
    @Autowired NodeRepository nodeRepository;
    @Autowired RobotRepository robotRepository;
    @Autowired NodeReservationRepository reservationRepository;
    @Autowired TransactionTemplate txTemplate;

    @Test
    void preDispatchCancel_fullRollback() {
        seed("PRE1");
        OrderResponse created = creationService.create(new OrderCreationCommand(
            OrderType.CART_DELIVERY, "PRE1-CART", "PRE1-PICK", "PRE1-DROP",
            RequesterType.OPERATOR, null, null));

        OrderResponse cancelled = cancelService.cancel(created.orderId(), "operator cancel");
        assertThat(cancelled.orderStatus()).isEqualTo(OrderStatus.CANCELLED);

        Cart cart = cartRepository.findById("PRE1-CART").orElseThrow();
        assertThat(cart.getStatus()).isEqualTo(CartStatus.IDLE);
        assertThat(cart.getCurrentOrderId()).isNull();
        assertThat(reservationRepository.findByOrderIdAndStatus(created.orderId(), ReservationStatus.ACTIVE))
            .isEmpty();
    }

    @Test
    void postDispatchCancel_keepReservationsAndCart_thenCleanupReleases() {
        seed("POST1");
        wm.stubFor(post(urlEqualTo("/tasks/dispatch_task"))
            .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody("""
                {"success": true,
                 "state": {"booking": {"id": "rmf-post-1"},
                            "status": "queued",
                            "dispatch": {"status": "dispatched",
                                          "assignment": {"fleet_name": "FleetA",
                                                          "expected_robot_name": "R-001"}}}}
                """)));
        wm.stubFor(post(urlEqualTo("/tasks/cancel_task"))
            .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody("""
                {"success": true}
                """)));

        OrderResponse created = creationService.create(new OrderCreationCommand(
            OrderType.CART_DELIVERY, "POST1-CART", "POST1-PICK", "POST1-DROP",
            RequesterType.OPERATOR, null, null));
        dispatchService.dispatch(created.orderId());

        // Manually mark PICK exec DONE (simulating phase progression)
        txTemplate.executeWithoutResult(s ->
            execRepository.findByOrderIdAndPhaseRole(created.orderId(), PhaseRole.PICK_ACTION)
                .ifPresent(e -> execRepository.markDoneIfNotDone(e.getExecId(), Instant.now())));

        OrderResponse cancelled = cancelService.cancel(created.orderId(), "post cancel");
        assertThat(cancelled.orderStatus()).isEqualTo(OrderStatus.CANCELLED);

        // Reservations kept ACTIVE because post-execution cancel
        long active = reservationRepository.findByOrderIdAndStatus(created.orderId(), ReservationStatus.ACTIVE).size();
        assertThat(active).isGreaterThan(0);

        // Cleanup: release reservations + finalize cart at drop
        OrderResponse cleaned = cleanupService.cleanup(created.orderId(),
            new CleanupRequest("post-cancel cleanup", "POST1-DROP", true));
        assertThat(cleaned.orderStatus()).isEqualTo(OrderStatus.CLEANUP_DONE);
        assertThat(reservationRepository.findByOrderIdAndStatus(created.orderId(), ReservationStatus.ACTIVE))
            .isEmpty();
    }

    @Test
    void manualFail_marksStatusAndKeepsReservations() {
        seed("MF1");
        wm.stubFor(post(urlEqualTo("/tasks/dispatch_task"))
            .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody("""
                {"success": true,
                 "state": {"booking": {"id": "rmf-mf-1"},
                            "status": "queued",
                            "dispatch": {"status": "dispatched",
                                          "assignment": {"fleet_name": "FleetA",
                                                          "expected_robot_name": "R-001"}}}}
                """)));
        wm.stubFor(post(urlEqualTo("/tasks/cancel_task"))
            .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody("""
                {"success": true}
                """)));
        OrderResponse created = creationService.create(new OrderCreationCommand(
            OrderType.CART_DELIVERY, "MF1-CART", "MF1-PICK", "MF1-DROP",
            RequesterType.OPERATOR, null, null));
        dispatchService.dispatch(created.orderId());

        OrderResponse failed = manualService.manualFail(created.orderId(), "robot dead");
        assertThat(failed.orderStatus()).isEqualTo(OrderStatus.MANUAL_FAIL);
        // Reservations kept
        long active = reservationRepository.findByOrderIdAndStatus(created.orderId(), ReservationStatus.ACTIVE).size();
        assertThat(active).isEqualTo(2);

        // Open execs should be CANCELLED
        var execs = execRepository.findByOrderIdOrderByTaskSeqAsc(created.orderId());
        long open = execs.stream().filter(e -> e.getTaskStatus() == TaskStatus.PENDING
                                            || e.getTaskStatus() == TaskStatus.IN_PROGRESS).count();
        assertThat(open).isZero();
    }

    @Test
    void cleanupAfterManualComplete_releasesReservationsAndCleansOrder() {
        seed("MC1");
        wm.stubFor(post(urlEqualTo("/tasks/dispatch_task"))
            .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody("""
                {"success": true,
                 "state": {"booking": {"id": "rmf-mc-1"},
                            "status": "queued",
                            "dispatch": {"status": "dispatched",
                                          "assignment": {"fleet_name": "FleetA",
                                                          "expected_robot_name": "R-001"}}}}
                """)));
        wm.stubFor(post(urlEqualTo("/tasks/cancel_task"))
            .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody("""
                {"success": true}
                """)));
        OrderResponse created = creationService.create(new OrderCreationCommand(
            OrderType.CART_DELIVERY, "MC1-CART", "MC1-PICK", "MC1-DROP",
            RequesterType.OPERATOR, null, null));
        dispatchService.dispatch(created.orderId());
        manualService.manualComplete(created.orderId(), "operator confirmed");

        OrderResponse cleaned = cleanupService.cleanup(created.orderId(),
            new CleanupRequest("cleanup after manual-complete", "MC1-DROP", true));
        assertThat(cleaned.orderStatus()).isEqualTo(OrderStatus.CLEANUP_DONE);
        assertThat(reservationRepository.findByOrderIdAndStatus(created.orderId(), ReservationStatus.ACTIVE))
            .isEmpty();
    }

    private void seed(String prefix) {
        Node pick = nodeRepository.save(Node.builder()
            .nodeId(prefix + "-PICK").nodeType("PICKDROP")
            .nodeState(NodeState.INUSE).enabled(true).build());
        Node drop = nodeRepository.save(Node.builder()
            .nodeId(prefix + "-DROP").nodeType("PICKDROP")
            .nodeState(NodeState.USABLE).enabled(true).build());
        cartRepository.save(Cart.builder()
            .cartId(prefix + "-CART").status(CartStatus.IDLE)
            .locationStatus(CartLocationStatus.NODE_MAPPED)
            .currentNodeId(pick.getNodeId()).build());
        if (robotRepository.findById("R-001").isEmpty()) {
            robotRepository.save(Robot.builder()
                .robotId("R-001").robotName("R-001").fleetName("FleetA")
                .opStatus("IDLE").connStatus("ONLINE").isCharging(false).build());
        }
    }
}
