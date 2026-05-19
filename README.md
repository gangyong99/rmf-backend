# RMF Backend

OpenRMF API Server 위에서 동작하는 Spring Boot 기반 Robot Fleet Management Backend.
v4.5 유스케이스 정의서를 기준으로 PICK-DROP Order (CART_DELIVERY / CART_RETURN) 의 생성 →
Dispatch → `/tasks` polling → phase 전이 → 종결까지 처리한다.

## 스택
- Spring Boot 3.4.4, Java 21
- Spring Data JPA + Hibernate 6
- Spring WebFlux (WebClient, RMF API 호출용)
- Flyway (`spring.jpa.hibernate.ddl-auto=validate`)
- MySQL 8.0+
- Lombok, springdoc-openapi
- Testcontainers MySQL + WireMock + JUnit 5

## 실행
```bash
# MySQL 준비 (포트 33306)
docker run --name rmf-mysql -e MYSQL_ROOT_PASSWORD=root \
  -e MYSQL_DATABASE=rmf_backend -p 33306:3306 -d mysql:8.0

# RMF API Server (이미 별도 모듈) 가동 후
./gradlew bootRun
```
- API 문서: `http://localhost:8080/swagger-ui.html`
- Health: `http://localhost:8080/actuator/health`

## API 요약

| Method | Path | 설명 |
|---|---|---|
| POST | `/api/orders/cart-delivery` | CART_DELIVERY Order 생성 (`autoDispatch` 기본 true) |
| POST | `/api/orders/cart-return` | CART_RETURN Order 생성 |
| POST | `/api/orders/{id}/dispatch` | 명시적 dispatch |
| POST | `/api/orders/{id}/cancel` | pre/post-execution cancel |
| POST | `/api/orders/{id}/manual-complete` | 운영자 수동 완료 |
| POST | `/api/orders/{id}/manual-fail` | 운영자 수동 실패 |
| POST | `/api/orders/{id}/cleanup` | reservation 해제 + 카트 보정 |
| GET  | `/api/orders/{id}` | order 조회 |
| GET  | `/api/orders/{id}/tasks` | tb_order_task_exec 목록 |
| GET  | `/api/rmf/tasks/mirror` | tb_rmf_task_mirror 목록 |

## 도메인 흐름
1. Order 생성 → `tb_order_task_exec` 4-row (MOVE/PICK/MOVE/DROP) + `tb_node_reservation` 2-row ACTIVE + cart RESERVED
2. Dispatch → RMF `POST /tasks/dispatch_task`, `state.booking.id` 를 `rmf_order_id` 로 저장
3. Mirror Scheduler (~7s) → `GET /tasks` → 모든 task `tb_rmf_task_mirror` upsert (source: BACKEND/RMF_NATIVE/UNKNOWN)
4. Active-order Scheduler (~1.5s) → 활성 order 별 `GET /tasks/{id}/state` → `tb_order_rmf_phase_exec` upsert → phase_role 별 idempotent 전이
5. `PICK_ACTION` 완료 → PICK reservation RELEASED, cart IN_TRANSIT
6. `DROP_ACTION` 완료 → DROP reservation RELEASED, cart IN_USE/IDLE, order DONE

## Source marker
Backend 가 생성하는 모든 RMF task 는 다음 marker 를 갖는다 (v4.5 §6.5).
- `requester = "backend-fms"`
- `labels = ["source=BACKEND", "backend_order_id={orderId}", "order_type={type}", "cart_id={cartId}"]`

## 핵심 설정 (`application.yml`)
```yaml
rmf:
  api:
    base-url: http://localhost:8000
    token: ""
  poll:
    mirror-interval-ms: 7000
    active-interval-ms: 1500
    mirror-page-size: 500
    shedlock-enabled: false   # 멀티 인스턴스에서만 true
order:
  creation:
    assert-node-state: false  # node_state 사전 검증을 강제하려면 true
```

## 테스트
```bash
./gradlew test
```
- Testcontainers 가 단일 MySQL 컨테이너를 JVM 전역으로 공유.
- WireMock 으로 RMF API 호출을 stub 한다.

## 확인 필요 (미해결)
- Compose task `description` JSON 형태: `ComposeTaskDescriptionDto.cartFourStep()` 의 한 곳에 캡슐화돼 있으므로 실제 fleet-adapter 와 검증 후 조정.
- `phase.category` 문자열과 `phase.detail` 의 target node id 경로 — `phase-role-mapping.yml` 의 룰 / `PhaseRoleMapper.extractTargetNodeId` 와 매칭 검증.
- RMF API auth — 운영 환경에서 Bearer token 사용 시 `rmf.api.token` 값 주입.
