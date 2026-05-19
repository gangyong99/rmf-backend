package com.rmfbackend.service.phase;

import static com.github.tomakehurst.wiremock.client.WireMock.aResponse;
import static com.github.tomakehurst.wiremock.client.WireMock.get;
import static com.github.tomakehurst.wiremock.client.WireMock.post;
import static com.github.tomakehurst.wiremock.client.WireMock.urlEqualTo;
import static com.github.tomakehurst.wiremock.client.WireMock.urlMatching;
import static org.assertj.core.api.Assertions.assertThat;

import com.github.tomakehurst.wiremock.WireMockServer;
import com.rmfbackend.AbstractMysqlContainerTest;
import com.rmfbackend.api.order.dto.OrderResponse;
import com.rmfbackend.domain.entity.Cart;
import com.rmfbackend.domain.entity.Node;
import com.rmfbackend.domain.entity.Order;
import com.rmfbackend.domain.entity.Robot;
import com.rmfbackend.domain.enums.CartLocationStatus;
import com.rmfbackend.domain.enums.CartStatus;
import com.rmfbackend.domain.enums.NodeState;
import com.rmfbackend.domain.enums.OrderStatus;
import com.rmfbackend.domain.enums.OrderType;
import com.rmfbackend.domain.enums.RequesterType;
import com.rmfbackend.domain.enums.ReservationStatus;
import com.rmfbackend.domain.enums.TaskStatus;
import com.rmfbackend.repository.CartRepository;
import com.rmfbackend.repository.NodeRepository;
import com.rmfbackend.repository.NodeReservationRepository;
import com.rmfbackend.repository.OrderRepository;
import com.rmfbackend.repository.OrderTaskExecRepository;
import com.rmfbackend.repository.RobotRepository;
import com.rmfbackend.service.order.OrderCreationCommand;
import com.rmfbackend.service.order.OrderCreationService;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

class CartDeliveryEndToEndIT extends AbstractMysqlContainerTest {

    static WireMockServer wm;

    @DynamicPropertySource
    static void rmfProps(DynamicPropertyRegistry r) {
        wm = new WireMockServer(0);
        wm.start();
        r.add("rmf.api.base-url", () -> "http://localhost:" + wm.port());
    }

    @Autowired OrderCreationService creationService;
    @Autowired com.rmfbackend.service.order.OrderDispatchService dispatchService;
    @Autowired ActiveOrderPollingService pollingService;
    @Autowired OrderRepository orderRepository;
    @Autowired OrderTaskExecRepository execRepository;
    @Autowired CartRepository cartRepository;
    @Autowired NodeRepository nodeRepository;
    @Autowired RobotRepository robotRepository;
    @Autowired NodeReservationRepository reservationRepository;

    @Test
    void happyPath_4Phases_progressOrderToDone_cartInUse_reservationsReleased() {
        seed();

        wm.stubFor(post(urlEqualTo("/tasks/dispatch_task"))
            .willReturn(aResponse().withHeader("Content-Type", "application/json")
                .withBody(dispatchOk("rmf-e2e-1", "R-001"))));

        OrderResponse created = creationService.create(new OrderCreationCommand(
            OrderType.CART_DELIVERY, "E2E-CART", "E2E-PICK", "E2E-DROP",
            RequesterType.OPERATOR, null, null));
        OrderResponse dispatched = dispatchService.dispatch(created.orderId());
        String orderId = dispatched.orderId();
        assertThat(dispatched.orderStatus()).isEqualTo(OrderStatus.DISPATCHED);

        // Step 1: PICK_ACTION completed (phase id 1) → cart IN_TRANSIT, PICK reservation RELEASED
        stubGetState("rmf-e2e-1",
            taskStateBody("rmf-e2e-1", "underway", "R-001",
                "E2E-PICK", "E2E-DROP", "E2E-CART", orderId,
                /*completed*/ new int[]{1}, /*active*/ 2, /*pending*/ new int[]{}));
        runPollTick(orderId);
        assertExecDone(orderId, 1);   // task_seq=1 → PICK
        assertExecNotDone(orderId, 2);
        Cart c1 = cartRepository.findById("E2E-CART").orElseThrow();
        assertThat(c1.getStatus()).isEqualTo(CartStatus.IN_TRANSIT);
        long pickActive = reservationRepository.countActive("E2E-PICK",
            com.rmfbackend.domain.enums.ReservationType.PICK);
        assertThat(pickActive).isZero();
        Order o1 = orderRepository.findById(orderId).orElseThrow();
        assertThat(o1.getOrderStatus()).isEqualTo(OrderStatus.IN_PROGRESS);

        // Step 2: DROP_ACTION completed (phase id 2) → order DONE, cart IN_USE
        stubGetState("rmf-e2e-1",
            taskStateBody("rmf-e2e-1", "completed", "R-001",
                "E2E-PICK", "E2E-DROP", "E2E-CART", orderId,
                new int[]{1, 2}, null, new int[]{}));
        runPollTick(orderId);

        Order done = orderRepository.findById(orderId).orElseThrow();
        assertThat(done.getOrderStatus()).isEqualTo(OrderStatus.DONE);
        assertThat(done.getCompletedAt()).isNotNull();
        Cart cF = cartRepository.findById("E2E-CART").orElseThrow();
        assertThat(cF.getStatus()).isEqualTo(CartStatus.IN_USE);
        assertThat(cF.getCurrentNodeId()).isEqualTo("E2E-DROP");
        assertThat(cF.getCurrentOrderId()).isNull();

        long anyActive = reservationRepository.findByOrderIdAndStatus(
            orderId, ReservationStatus.ACTIVE).size();
        assertThat(anyActive).isZero();
    }

    @Test
    void idempotency_repeatedSameTaskStateDoesNotDoubleApply() {
        seed("IDEM");
        wm.stubFor(post(urlEqualTo("/tasks/dispatch_task"))
            .willReturn(aResponse().withHeader("Content-Type", "application/json")
                .withBody(dispatchOk("rmf-idem-1", "R-001"))));
        OrderResponse created = creationService.create(new OrderCreationCommand(
            OrderType.CART_DELIVERY, "IDEM-CART", "IDEM-PICK", "IDEM-DROP",
            RequesterType.OPERATOR, null, null));
        OrderResponse dispatched = dispatchService.dispatch(created.orderId());
        String orderId = dispatched.orderId();

        // PICK done, DROP still pending
        String stateJson = taskStateBody("rmf-idem-1", "underway", "R-001",
            "IDEM-PICK", "IDEM-DROP", "IDEM-CART", orderId,
            new int[]{1}, 2, new int[]{});
        stubGetState("rmf-idem-1", stateJson);

        // Apply 3 times
        runPollTick(orderId);
        runPollTick(orderId);
        runPollTick(orderId);

        // PICK exec DONE once, DROP exec still PENDING
        var execs = execRepository.findByOrderIdOrderByTaskSeqAsc(orderId);
        assertThat(execs).hasSize(2);
        assertThat(execs.get(0).getTaskStatus()).isEqualTo(TaskStatus.DONE);
        assertThat(execs.get(1).getTaskStatus()).isEqualTo(TaskStatus.PENDING);

        // Reservation: PICK released, DROP still ACTIVE
        long pickActive = reservationRepository.countActive("IDEM-PICK",
            com.rmfbackend.domain.enums.ReservationType.PICK);
        long dropActive = reservationRepository.countActive("IDEM-DROP",
            com.rmfbackend.domain.enums.ReservationType.DROP);
        assertThat(pickActive).isZero();
        assertThat(dropActive).isEqualTo(1);

        Cart c = cartRepository.findById("IDEM-CART").orElseThrow();
        assertThat(c.getStatus()).isEqualTo(CartStatus.IN_TRANSIT);
    }

    private void runPollTick(String orderId) {
        Order order = orderRepository.findById(orderId).orElseThrow();
        var events = pollingService.pollOne(order);
        if (!events.isEmpty()) pollingService.handleTransitions(events);
    }

    private void assertExecDone(String orderId, int seq) {
        var execs = execRepository.findByOrderIdOrderByTaskSeqAsc(orderId);
        assertThat(execs.get(seq - 1).getTaskStatus()).isEqualTo(TaskStatus.DONE);
    }

    private void assertExecNotDone(String orderId, int seq) {
        var execs = execRepository.findByOrderIdOrderByTaskSeqAsc(orderId);
        assertThat(execs.get(seq - 1).getTaskStatus()).isNotEqualTo(TaskStatus.DONE);
    }

    private void stubGetState(String rmfTaskId, String body) {
        wm.stubFor(get(urlMatching("/tasks/" + rmfTaskId + "/state.*"))
            .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody(body)));
        wm.stubFor(get(urlMatching("/tasks\\?.*"))
            .willReturn(aResponse().withHeader("Content-Type", "application/json").withBody("[]")));
    }

    private void seed() { seed("E2E"); }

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
        robotRepository.save(Robot.builder()
            .robotId("R-001").robotName("R-001").fleetName("FleetA")
            .opStatus("IDLE").connStatus("ONLINE").isCharging(false).build());
    }

    private String dispatchOk(String taskId, String robot) {
        return """
            {"success": true,
             "state": {
                "booking": {"id": "%s"},
                "status": "queued",
                "dispatch": {"status": "dispatched",
                              "assignment": {"fleet_name": "FleetA",
                                              "expected_robot_name": "%s"}}
             }}
            """.formatted(taskId, robot);
    }

    private String taskStateBody(String taskId, String status, String robot,
                                 String pickNode, String dropNode, String cartId,
                                 String orderId, int[] completed, Integer active, int[] pending) {
        String labels = """
            ["source=BACKEND",
             "backend_order_id=%s",
             "order_type=CART_DELIVERY",
             "cart_id=%s"]
            """.formatted(orderId, cartId);
        // 2-phase compose: perform_action(pickup) -> perform_action(dropoff)
        String phases = """
            {
              "1": {"id": 1, "category": "perform_action",
                    "detail": {"category": "pickup",
                                "description": {"category": "pickup", "place": "%s"}},
                    "final_event_id": 1,
                    "events": {"1": {"id": 1, "status": "completed"}}},
              "2": {"id": 2, "category": "perform_action",
                    "detail": {"category": "dropoff",
                                "description": {"category": "dropoff", "place": "%s"}},
                    "final_event_id": 2,
                    "events": {"2": {"id": 2, "status": "completed"}}}
            }
            """.formatted(pickNode, dropNode);
        String completedJson = arr(completed);
        String pendingJson = arr(pending);
        String activeJson = active == null ? "null" : active.toString();

        return """
            {
              "booking": {"id": "%s", "requester": "backend-fms", "labels": %s},
              "category": "compose",
              "status": "%s",
              "assigned_to": {"group": "FleetA", "name": "%s"},
              "phases": %s,
              "completed": %s,
              "active": %s,
              "pending": %s
            }
            """.formatted(taskId, labels, status, robot, phases,
                          completedJson, activeJson, pendingJson);
    }

    private String arr(int[] xs) {
        StringBuilder sb = new StringBuilder("[");
        for (int i = 0; i < xs.length; i++) {
            if (i > 0) sb.append(",");
            sb.append(xs[i]);
        }
        sb.append("]");
        return sb.toString();
    }
}
