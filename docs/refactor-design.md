# Robot Fleet Management System — 유스케이스 정의서
> v4.5 | MOVE task 추가 + RMF `/tasks` phase 기반 Order/Task 추적 + RMF-native Task mirror/source marker 정책 반영 + Backend 외부 노출 API 섹션 제외

---

## 0. 변경 요약

본 문서는 기존 v4.4 초안을 기반으로 MOVE task 추가 정책을 반영한다.

1. **Order/Task의 논리 진행 상태는 OpenRMF API Server의 `/tasks` phase 상태를 primary source로 추적한다.**
2. **VDA5050 State는 Order 진행 판단의 primary가 아니라, Robot 상태·위치·ERROR/MANUAL/DOWN·heartbeat·물리 검증용 source로 사용한다.**
3. **Cart의 배송/반납 상태는 `tb_cart.status`에 직접 저장하지 않고, 활성 `order_type`과 RMF phase 진행 상태를 조합해 파생한다.**
4. **Backend가 외부에 노출하는 REST API 명세는 본 문서에서 제외한다.**
5. **Backend DB는 업무 상태, 예약, 이력, 후처리 상태의 단일 저장소로 유지한다.**
6. **Backend가 생성한 RMF Task에는 `requester`와 `labels` 기반 source marker를 반드시 부여한다.**
7. **OpenRMF에 존재하는 모든 Task는 `tb_rmf_task_mirror`에 mirror하고, Backend-managed / RMF-native / UNKNOWN으로 분류한다.**
8. **RMF-native Task는 업무 Order로 자동 변환하지 않으며, Cart/Node reservation 및 `cart.status`를 변경하지 않는다.**
9. **RMF-native Task 수행 robot은 Backend dispatch 요청에서 선제 제외하지 않고, OpenRMF task allocation에 맡긴다.**
10. **Backend direct/robot task 요청 시에는 대상 robot에 active RMF-native Task가 있으면 기본적으로 거부하거나 운영자 확인을 요구한다.**
11. **`tb_order_task_exec.task_type`에 `MOVE`를 추가하여 이동 자체도 업무 Task로 추적한다.**
12. **`GO_TO_PICK`, `GO_TO_DROP` 등 RMF 이동 phase는 각각 `MOVE` task와 1:1 매핑한다.**

---

## 1. 시스템 개요 및 경계

**역할:** OpenRMF 상위에서 동작하는 Spring Boot 기반 Fleet Management Backend.

Backend는 Order 명세 작성, 리소스 예약, OpenRMF 위임, 업무 상태 저장, 운영자 개입 처리, 후처리 관리를 담당한다. 실제 로봇 실행과 task 스케줄링은 OpenRMF에 위임한다.

### 1.1 역할 분담

| 주체 | 담당 |
|---|---|
| Backend | Order 명세 작성, 리소스 예약, OpenRMF 위임, source marker 부여, `/tasks` phase polling, RMF task mirror, 업무 상태 저장, 운영자 개입 처리 |
| OpenRMF | task 스케줄링, 로봇 배정, VDA5050 Order 발행, task/phase 상태 제공 |
| Robot | VDA5050 State 발신, 실제 이동·action 수행 |
| GPS/RTLS | Cart 위치 측정, Node 물리 점유 추정 |
| System Scheduler | `/tasks` polling, RMF task mirror sync, heartbeat 감시, 정합성 체크, watchdog 처리 |

### 1.2 메시지 흐름

```text
Operator / WMS / MES
      │
      ▼
   Backend
      │
      │ 1. Order 생성, Cart/Node 예약
      │
      ├── master order + task list ─────────▶ OpenRMF API Server
      │                                         │
      │                                         │ task scheduling / robot assignment
      │                                         ▼
      │                                   OpenRMF VDA5050 Bridge
      │                                         │
      │                                         ▼ MQTT VDA5050 Order
      │                                      Robot
      │
      │ 2. rmf_order_id / robot_id 기록
      │
      ├── GET /tasks/{rmf_order_id} polling ──▶ OpenRMF API Server
      │◀─────────────────────────────────────── phase status
      │
      │ 3. phase 상태 기반 Order/Task/Cart/Reservation 전이
      │
      ▲
      │ MQTT VDA5050 State
      │ - Robot 상태
      │ - 위치
      │ - error/manual/down
      │ - heartbeat
      │ - 물리 검증
      │
    Robot

비상정지 등 긴급 제어:
Backend ── MQTT instantAction ──▶ Robot  (OpenRMF 우회 가능)
```
#### RMF-native Task 관측 흐름

```text
OpenRMF Dashboard / 외부 RMF Client / 기타 RMF 연동 시스템
      │
      ▼
OpenRMF API Server
      │
      │ RMF Task 생성
      ▼
System Scheduler
      │
      ├── GET /tasks 전체 또는 변경분 조회
      │
      ▼
Backend
      │
      ├─ source marker 있음      → Backend-managed Task
      ├─ source marker 없음      → RMF-native 또는 UNKNOWN Task
      │
      ▼
tb_rmf_task_mirror 저장

RMF-native Task:
  - tb_order로 자동 변환하지 않음
  - cart/node reservation 변경 없음
  - cart.status 변경 없음
  - 운영 화면에는 "외부 RMF Task"로 표시
```


### 1.3 핵심 설계 결정

| # | 결정 | 근거 |
|---|---|---|
| 1 | Backend는 Order 명세와 리소스 관리를 담당하고 실행은 OpenRMF에 위임한다 | RMF가 task scheduling과 traffic coordination의 주체 |
| 2 | Order ↔ OpenRMF 연결키는 `rmf_order_id`로 둔다 | OpenRMF task 조회와 정합성 확인의 기준 |
| 3 | Order/Task 논리 진행은 `/tasks` phase 상태를 primary로 추적한다 | MOVE/PICK/DROP phase 완료를 RMF task lifecycle 기준으로 일관되게 판단 가능 |
| 4 | VDA5050 `orderId`는 Backend 연결키로 사용하지 않는다 | 랜덤/외부 생성 가능성이 있고 Backend 업무 Order와 직접 대응하지 않을 수 있음 |
| 5 | `robot_id`는 Dispatch 응답 또는 `/tasks` 결과에서 확보해 `tb_order.robot_id`에 기록한다 | VDA5050 State 수신 시 Robot/Order 정합성 확인에 사용 |
| 6 | VDA5050 State는 Robot 상태의 primary source이다 | ERROR, MANUAL, 위치, battery, heartbeat는 Robot이 직접 보고한 State가 가장 직접적 |
| 7 | Cart 배송/반납 여부는 `cart.status`가 아니라 활성 Order의 `order_type`으로 판단한다 | 배송/반납은 Cart 자체 속성이 아니라 현재 수행 중인 업무의 의미 |
| 8 | Node 물리 점유와 Node 예약은 분리한다 | 실물 점유는 GPS/RTLS, 업무 예약은 Order 생성/진행이 관리 |
| 9 | Backend-generated RMF Task에는 source marker를 넣는다 | `/tasks`에서 Backend-managed Task와 RMF-native Task를 안정적으로 구분 |
| 10 | RMF-native Task는 업무 Order로 자동 변환하지 않는다 | Cart/Node/Order 의미가 불명확하므로 업무 리소스 변경 금지 |
| 11 | RMF 전체 task는 `tb_rmf_task_mirror`에 저장한다 | Backend 외부에서 생성된 RMF Task도 운영 관점에서 관측 필요 |
| 12 | Dispatch와 Direct의 robot 제외 정책을 분리한다 | Dispatch는 RMF allocation에 맡기고, Direct는 Backend가 특정 robot을 지정하므로 사전 검증 필요 |
| 13 | Emergency/Cancel/Resume 제어는 RMF-native 점유 제한에서 제외한다 | 안전·복구성 제어는 외부 task 수행 중인 robot에도 가능해야 함 |
| 14 | Adopt는 수동 기능으로만 고려한다 | RMF-native Task의 업무 의미는 자동 추론하지 않음 |
| 15 | MOVE를 업무 Task로 포함한다 | 이동 실패, direct move, staging, patrol, KPI 추적을 업무 관점에서 관리 |
| 16 | RMF 이동 phase는 MOVE task에 연결한다 | GO_TO_PICK/GO_TO_DROP phase를 업무 task 실행 이력과 1:1 대응 |

### 1.4 상태 source of truth 분리

| 대상 | Primary source | Backend DB 반영 |
|---|---|---|
| Order 전체 상태 | RMF `/tasks` status + phase 상태 | `tb_order.order_status` |
| MOVE/PICK/DROP task 상태 | RMF `/tasks` phase 상태 | `tb_order_task_exec.task_status` |
| RMF phase 원본 상태 | RMF `/tasks` phase 상태 | `tb_order_rmf_phase_exec` |
| RMF 전체 task mirror | RMF `/tasks` 전체 목록 | `tb_rmf_task_mirror` |
| Robot 상태 | VDA5050 State | `tb_robot` |
| Robot 위치 | VDA5050 State | `tb_robot.pos_x/y/theta` |
| Robot heartbeat | VDA5050 State 수신 시각 | `tb_robot.last_heartbeat_at` |
| Cart 업무 상태 | Order 생성 + RMF phase 전이 | `tb_cart.status` |
| Cart 위치 신뢰도 | GPS/RTLS + 후처리 | `tb_cart.location_status`, `current_node_id` |
| Node 물리 점유 | GPS/RTLS scheduler | `tb_node.node_state` |
| Node 주문 예약 | Order 생성 + PICK/DROP phase 완료 | `tb_node_reservation` |

---

## 2. 데이터베이스 스키마

### 2.1 맵 및 노드

#### tb_map

| 컬럼 | 타입 | 설명 |
|---|---|---|
| map_id | VARCHAR PK | 맵 식별자 |
| map_name | VARCHAR | 맵 이름 |
| version | INT | 수정 시 증가 |

#### tb_node

| 컬럼 | 타입 | 설명 |
|---|---|---|
| node_id | VARCHAR PK | 노드 식별자 |
| map_id | VARCHAR FK | `tb_map.map_id` |
| node_type | ENUM | PICKDROP / CHARGE / NORMAL |
| node_state | ENUM | USABLE / INUSE / BLOCKED |
| pos_x | DECIMAL | 맵 좌표 X |
| pos_y | DECIMAL | 맵 좌표 Y |
| enabled | BOOLEAN | 운용 가능 여부 |

`node_state`는 **물리적 점유 상태만** 표현한다.

| node_state | 의미 |
|---|---|
| USABLE | 카트 없음, 사용 가능 |
| INUSE | 카트가 물리적으로 점유 중 |
| BLOCKED | 운영자가 강제 차단 |

주문 예약은 `tb_node.node_state`가 아니라 `tb_node_reservation`에서 관리한다.

#### tb_edge

| 컬럼 | 타입 | 설명 |
|---|---|---|
| edge_id | VARCHAR PK | edge 식별자 |
| map_id | VARCHAR FK | `tb_map.map_id` |
| from_node_id | VARCHAR FK | 시작 node |
| to_node_id | VARCHAR FK | 종료 node |
| distance | DECIMAL | 거리 |
| bidirectional | BOOLEAN | 양방향 여부 |

#### tb_node_reservation — 주문의 노드 예약

| 컬럼 | 타입 | 설명 |
|---|---|---|
| reservation_id | VARCHAR PK | 예약 식별자 |
| node_id | VARCHAR FK | 예약 대상 node |
| order_id | VARCHAR FK | 예약을 만든 order |
| reservation_type | ENUM | PICK / DROP / CHARGE / PARKING |
| status | ENUM | ACTIVE / RELEASED |
| created_at | TIMESTAMP | 생성 시각 |
| released_at | TIMESTAMP nullable | 해제 시각 |

원칙:

```text
주문 생성 시:
  PICK/DROP 대상 노드에 ACTIVE reservation 생성

PICK phase completed:
  PICK reservation RELEASED

DROP phase completed:
  DROP reservation RELEASED

Pre-실행 취소:
  전체 reservation RELEASED

Post-실행 수동 처리:
  reservation 유지 후 cleanup에서 RELEASED
```

---

### 2.2 로봇

#### tb_robot_type

| 컬럼 | 타입 | 설명 |
|---|---|---|
| robot_type_id | VARCHAR PK | 로봇 타입 식별자 |
| type_name | VARCHAR | 타입 이름 |
| map_id | VARCHAR FK | 기본 운용 map |
| manufacturer | VARCHAR | 제조사 |
| protocol_type | ENUM | VDA5050 / CUSTOM |
| supported_actions | JSON | 지원 action/command 목록 |

#### tb_robot

| 컬럼 | 타입 | 설명 |
|---|---|---|
| robot_id | VARCHAR PK | 로봇 식별자 |
| robot_type_id | VARCHAR FK | `tb_robot_type.robot_type_id` |
| robot_name | VARCHAR | 로봇 표시 이름 |
| serial_number | VARCHAR UQ | 제조사 serial |
| op_status | ENUM | IDLE / RUN / ERROR / MANUAL_OVERRIDE / DOWN |
| conn_status | ENUM | ONLINE / CONN_LOST |
| operating_mode | VARCHAR | VDA5050 원본값, 예: AUTOMATIC / MANUAL |
| battery_pct | DECIMAL | 배터리 잔량 |
| is_charging | BOOLEAN | 충전 여부 |
| pos_x | DECIMAL | 현재 위치 X |
| pos_y | DECIMAL | 현재 위치 Y |
| pos_theta | DECIMAL nullable | 방향각 |
| pos_updated_at | TIMESTAMP | 위치 마지막 갱신 시각 |
| last_node_id | VARCHAR nullable | VDA5050 lastNodeId 또는 근접 node |
| last_heartbeat_at | TIMESTAMP | 마지막 State 수신 시각 |
| mqtt_topic_prefix | VARCHAR | VDA5050 MQTT topic prefix |

Robot 상태 판정 우선순위:

```text
1. errors 존재                 → ERROR
2. operating_mode == MANUAL    → MANUAL_OVERRIDE
3. driving == true             → RUN
4. 그 외                       → IDLE
5. heartbeat 장기 미수신        → DOWN 또는 CONN_LOST
```

---

### 2.3 카트

#### tb_cart

| 컬럼 | 타입 | 설명 |
|---|---|---|
| cart_id | VARCHAR PK | 카트 식별자 |
| cart_code | VARCHAR UQ | 물리 바코드/태그 |
| status | ENUM | IDLE / RESERVED / IN_TRANSIT / IN_USE / MISSING |
| location_status | ENUM | NODE_MAPPED / GPS_ONLY / UNKNOWN |
| current_node_id | VARCHAR FK nullable | 현재 매핑 node. `GPS_ONLY`/`UNKNOWN`이면 null 가능 |
| current_order_id | VARCHAR FK nullable | 현재 이 카트를 점유 중인 order. 조회 최적화용 denormalize |
| gps_x | DECIMAL nullable | 실시간 GPS X |
| gps_y | DECIMAL nullable | 실시간 GPS Y |
| gps_updated_at | TIMESTAMP nullable | GPS 마지막 수신 시각 |

`status`와 `location_status`는 분리한다.

| 구분 | 의미 |
|---|---|
| status | 카트의 업무 점유 상태 |
| location_status | 카트 위치를 node 기준으로 신뢰할 수 있는지 |

#### cart.status 정의

| status | 의미 |
|---|---|
| IDLE | 사용 가능, 배송/반납 order에 배정 가능 |
| RESERVED | 특정 order에 예약됨. 아직 카트를 싣고 이동 중은 아님 |
| IN_TRANSIT | 로봇이 카트를 싣고 이동 중 |
| IN_USE | 현장에 배치되어 사용 중 |
| MISSING | 위치 또는 실물 상태가 불명확하여 자동 배정 불가 |

#### cart.location_status 정의

| location_status | 의미 |
|---|---|
| NODE_MAPPED | 카트가 특정 node에 매핑됨 |
| GPS_ONLY | GPS 위치는 있으나 node 임계값 밖에 있음 |
| UNKNOWN | GPS 없음 또는 위치 신뢰 불가 |

#### 배송/반납 상태는 파생한다

`DELIVERING`, `RETURNING` 같은 표현은 DB에 직접 저장하지 않고 다음 조합으로 파생한다.

```text
cart.status + active_order.order_type + current_rmf_phase
```

예시:

| cart.status | active order_type | 파생 표시 상태 |
|---|---|---|
| IDLE | 없음 | AVAILABLE |
| IN_USE | 없음 | IN_USE |
| RESERVED | CART_DELIVERY | DELIVERY_RESERVED |
| IN_TRANSIT | CART_DELIVERY | DELIVERING |
| RESERVED | CART_RETURN | RETURN_RESERVED |
| IN_TRANSIT | CART_RETURN | RETURNING |
| MISSING | 무관 | MISSING |
| location_status=GPS_ONLY | 무관 | LOCATION_UNCERTAIN |
| location_status=UNKNOWN | 무관 | LOCATION_UNKNOWN |

---

### 2.4 Order-Task-RMF Phase 구조

기본 원칙:

```text
업무 Order       : tb_order
업무 Task 실행   : tb_order_task_exec
RMF phase 추적   : tb_order_rmf_phase_exec
```

`tb_order_task_exec`는 Backend 업무 관점의 MOVE/PICK/DROP/WAYPOINT/CHARGE task 이력을 저장한다.

`tb_order_rmf_phase_exec`는 OpenRMF `/tasks` 응답에서 노출되는 phase 단위 상태를 저장한다.

#### 구조 개념

```text
tb_order_type_template
  └─ order_type별 업무 task 정의

주문 생성 시
  ├─ tb_order 생성
  ├─ tb_order_task_exec 생성
  └─ tb_node_reservation 생성

OpenRMF dispatch 후
  ├─ tb_order.rmf_order_id 기록
  ├─ tb_order.robot_id 기록
  └─ /tasks phase polling으로 tb_order_rmf_phase_exec upsert

/tasks phase completed 감지 시
  ├─ 관련 tb_order_task_exec 전이
  ├─ tb_node_reservation 해제
  ├─ tb_cart 상태 전이
  └─ tb_order 상태 전이
```


#### Backend-managed Task와 RMF-native Task 구분

OpenRMF에 존재하는 task는 모두 같은 `/tasks` API에서 관측될 수 있다. Backend는 이를 다음 세 범주로 분류한다.

| 구분 | 정의 | Backend 처리 |
|---|---|---|
| BACKEND | Backend가 생성하고 source marker 또는 `rmf_order_id`로 `tb_order`와 연결되는 task | `tb_order`, `tb_order_task_exec`, `tb_order_rmf_phase_exec`, Cart/Reservation 전이 가능 |
| RMF_NATIVE | RMF Dashboard, 외부 RMF Client 등 Backend를 거치지 않고 생성된 task | `tb_rmf_task_mirror`에만 저장, 업무 리소스 변경 금지 |
| UNKNOWN | marker가 없고 생성 주체를 확정할 수 없는 task | `tb_rmf_task_mirror`에 저장, 운영자 확인 대상 |

기본 원칙:

```text
Backend-managed Task:
  /tasks phase → Backend 업무 Order/Task/Cart/Reservation 전이 가능

RMF-native / UNKNOWN Task:
  /tasks phase → mirror/관측/알림만 수행
  업무 Order 자동 생성 금지
  cart.status 변경 금지
  tb_node_reservation 변경 금지
```

#### tb_order

| 컬럼 | 타입 | 설명 |
|---|---|---|
| order_id | VARCHAR PK | Backend 통합 Order ID |
| order_type | ENUM | CART_DELIVERY / CART_RETURN / DIRECT_MOVE / PATROL / INSPECTION / CHARGE / ... |
| order_status | ENUM | CREATED / DISPATCHED / IN_PROGRESS / DONE / CANCELLED / MANUAL_COMPLETE / MANUAL_FAIL / CLEANUP_DONE |
| rmf_order_id | VARCHAR nullable | OpenRMF task/order 식별자 |
| robot_id | VARCHAR FK nullable | 실제 배정 로봇. Dispatch 또는 `/tasks`에서 기록 |
| priority | INT | OpenRMF priority 전달용 |
| requester_type | ENUM | OPERATOR / WMS / MES / SYSTEM |
| resolved_by | VARCHAR nullable | 수동 처리 운영자 ID |
| resolve_reason | TEXT nullable | 수동 실패/취소 사유 |
| created_at | TIMESTAMP | 생성 시각 |
| dispatched_at | TIMESTAMP nullable | OpenRMF 위임 성공 시각 |
| started_at | TIMESTAMP nullable | RMF phase underway 감지 시각 |
| completed_at | TIMESTAMP nullable | 완료/취소/수동 처리 시각 |

#### tb_order_type_template

| 컬럼 | 타입 | 설명 |
|---|---|---|
| template_task_id | VARCHAR PK | 템플릿 task 식별자 |
| order_type | ENUM | CART_DELIVERY / CART_RETURN / DIRECT_MOVE / PATROL / INSPECTION / CHARGE / ... |
| task_seq | INT | 업무 task 순서 |
| task_type | ENUM | MOVE / PICK / DROP / WAYPOINT / INSPECT / CHARGE / WAIT / ACTION / ... |
| default_params | JSON | 기본 파라미터 |

`MOVE`는 단순 이동, PICK 전 이동, DROP 전 이동, staging 이동, patrol 이동, direct move를 모두 표현하는 업무 task이다.

예시:

| template_task_id | order_type | task_seq | task_type |
|---|---|---:|---|
| T-001 | CART_DELIVERY | 1 | MOVE |
| T-002 | CART_DELIVERY | 2 | PICK |
| T-003 | CART_DELIVERY | 3 | MOVE |
| T-004 | CART_DELIVERY | 4 | DROP |
| T-005 | CART_RETURN | 1 | MOVE |
| T-006 | CART_RETURN | 2 | PICK |
| T-007 | CART_RETURN | 3 | MOVE |
| T-008 | CART_RETURN | 4 | DROP |
| T-009 | DIRECT_MOVE | 1 | MOVE |
| T-010 | PATROL | 1 | MOVE |
| T-011 | PATROL | 2 | MOVE |

#### tb_order_task_exec

| 컬럼 | 타입 | 설명 |
|---|---|---|
| exec_id | VARCHAR PK | 업무 task 실행 식별자 |
| order_id | VARCHAR FK | `tb_order.order_id` |
| template_task_id | VARCHAR FK | 참조한 template task |
| task_seq | INT | 업무 task 순서 |
| task_type | ENUM | MOVE / PICK / DROP / WAYPOINT / INSPECT / CHARGE / WAIT / ACTION / ... |
| node_id | VARCHAR FK nullable | 업무 task 대상 node |
| cart_id | VARCHAR FK nullable | Cart 관련 MOVE/PICK/DROP 대상 cart. 단순 MOVE이면 null 가능 |
| robot_id | VARCHAR FK nullable | 실제 수행 로봇 |
| params | JSON | 주문별 override 파라미터 |
| task_status | ENUM | PENDING / IN_PROGRESS / DONE / FAILED / CANCELLED |
| started_at | TIMESTAMP nullable | 관련 RMF phase underway 감지 시각 |
| completed_at | TIMESTAMP nullable | 관련 RMF phase completed 감지 시각 |
| detection_method | ENUM nullable | RMF_PHASE / RMF_TASK_TERMINAL / ROBOT_STATE_INFERRED / WATCHDOG / OPERATOR |
| created_at | TIMESTAMP | 생성 시각 |

`detection_method`의 기본값은 `RMF_PHASE`이다. VDA5050 State 기반 추론은 primary가 아니라 예외 보정용으로만 사용한다.

MOVE task는 RMF의 go_to_place / move 계열 phase와 연결된다. Cart 배송/반납에서 MOVE task는 다음처럼 해석한다.

```text
CART_DELIVERY:
  MOVE to pickNode → PICK → MOVE to dropNode → DROP

CART_RETURN:
  MOVE to pickNode → PICK → MOVE to returnNode → DROP

DIRECT_MOVE:
  MOVE to targetNode
```

#### tb_order_rmf_phase_exec — RMF `/tasks` phase 추적

| 컬럼 | 타입 | 설명 |
|---|---|---|
| phase_exec_id | VARCHAR PK | Backend phase 추적 row 식별자 |
| order_id | VARCHAR FK | Backend order |
| exec_id | VARCHAR FK nullable | 관련 업무 task. GO_TO_PICK/GO_TO_DROP 등 이동 phase는 MOVE exec에 연결 |
| rmf_order_id | VARCHAR | OpenRMF task/order 식별자 |
| phase_seq | INT | RMF phase 순서 |
| phase_role | ENUM | GO_TO_PICK / PICK_ACTION / GO_TO_DROP / DROP_ACTION / MOVE / WAYPOINT / CHARGE / WAIT / OTHER |
| rmf_phase_id | VARCHAR nullable | OpenRMF phase id. 없으면 phase_seq/role 조합 사용 |
| rmf_phase_name | VARCHAR nullable | OpenRMF phase display/name |
| rmf_phase_status | ENUM | PENDING / UNDERWAY / COMPLETED / FAILED / CANCELLED / SKIPPED / UNKNOWN |
| started_at | TIMESTAMP nullable | UNDERWAY 최초 감지 시각 |
| completed_at | TIMESTAMP nullable | COMPLETED 최초 감지 시각 |
| last_seen_at | TIMESTAMP | 마지막 polling 시각 |
| raw_phase | JSON nullable | `/tasks` phase 원본 일부 저장 |

`phase_role`은 Backend가 업무 전이를 결정하기 위한 normalized role이다.

예시 매핑:

| RMF phase | phase_role | 연결 업무 task |
|---|---|---|
| move/go_to_pick/place:N001 | GO_TO_PICK | MOVE exec, target=pickNode |
| perform_action:pick | PICK_ACTION | PICK exec |
| move/go_to_drop/place:N002 | GO_TO_DROP | MOVE exec, target=dropNode |
| perform_action:drop | DROP_ACTION | DROP exec |
| go_to_place/place:N010 | MOVE | MOVE exec, target=N010 |

---


#### tb_rmf_task_mirror — RMF Task Mirror

OpenRMF `/tasks`에서 관측되는 모든 task를 mirror한다. Backend-managed task뿐 아니라 RMF-native task도 이 테이블에 저장한다.

| 컬럼 | 타입 | 설명 |
|---|---|---|
| rmf_task_id | VARCHAR PK | OpenRMF task/order 식별자 |
| source_type | ENUM | BACKEND / RMF_NATIVE / UNKNOWN |
| linked_order_id | VARCHAR nullable | Backend `tb_order.order_id`. RMF-native이면 null |
| requester | VARCHAR nullable | RMF task request의 requester |
| labels_json | JSON nullable | RMF task request의 labels 원본 |
| marker_backend_order_id | VARCHAR nullable | labels에서 추출한 backend order id |
| marker_source | VARCHAR nullable | labels에서 추출한 source 값 |
| rmf_category | VARCHAR nullable | RMF task category |
| rmf_status | VARCHAR | RMF task 전체 상태 |
| assigned_fleet | VARCHAR nullable | RMF assigned fleet |
| assigned_robot_id | VARCHAR nullable | RMF assigned robot |
| phase_summary_json | JSON nullable | phase role/status 요약 |
| raw_task_json | JSON nullable | `/tasks` 응답 원본 또는 일부 |
| first_seen_at | TIMESTAMP | 최초 관측 시각 |
| last_seen_at | TIMESTAMP | 마지막 관측 시각 |
| terminal_at | TIMESTAMP nullable | completed/canceled/failed 등 terminal 최초 감지 시각 |

`source_type` 판정 우선순위:

```text
1. labels.backend_order_id 또는 labels.intg_order_id가 있고 tb_order와 매칭됨
   → BACKEND

2. rmf_task_id가 tb_order.rmf_order_id와 매칭됨
   → BACKEND

3. requester가 backend-fms 등 Backend 식별자이고, linked_order_id를 확인할 수 있음
   → BACKEND

4. marker가 없고 RMF task가 외부에서 생성된 것으로 판단됨
   → RMF_NATIVE

5. 판단 불가
   → UNKNOWN
```

RMF-native task 처리 원칙:

```text
RMF_NATIVE:
  - tb_order 자동 생성 금지
  - tb_order_task_exec 자동 생성 금지
  - tb_node_reservation 변경 금지
  - tb_cart.status 변경 금지
  - 운영 화면에는 "외부 RMF Task"로 표시
  - 필요 시 운영자 수동 Adopt 또는 Cancel 고려

UNKNOWN:
  - RMF_NATIVE와 동일하게 보수 처리
  - 운영자 확인 우선
```


### 2.5 이력 로그

#### tb_order_status_log

| 컬럼 | 타입 | 설명 |
|---|---|---|
| log_id | BIGINT PK | AUTO_INCREMENT |
| order_id | VARCHAR FK | 대상 order |
| prev_status | VARCHAR | 이전 상태 |
| new_status | VARCHAR | 신규 상태 |
| changed_by | VARCHAR | SYSTEM / operator_id |
| reason | TEXT nullable | 사유 |
| created_at | TIMESTAMP | 생성 시각 |

#### tb_task_exec_log

| 컬럼 | 타입 | 설명 |
|---|---|---|
| log_id | BIGINT PK | AUTO_INCREMENT |
| exec_id | VARCHAR FK | 대상 task exec |
| prev_status | VARCHAR | 이전 상태 |
| new_status | VARCHAR | 신규 상태 |
| changed_by | VARCHAR | SYSTEM / operator_id |
| reason | TEXT nullable | 사유 |
| created_at | TIMESTAMP | 생성 시각 |

#### tb_robot_state_log

| 컬럼 | 타입 | 설명 |
|---|---|---|
| log_id | BIGINT PK | AUTO_INCREMENT |
| robot_id | VARCHAR FK | 대상 robot |
| op_status | ENUM | 판정된 op_status |
| conn_status | ENUM | 연결 상태 |
| battery_pct | DECIMAL | 배터리 |
| pos_x | DECIMAL | X |
| pos_y | DECIMAL | Y |
| pos_theta | DECIMAL | 방향각 |
| last_node_id | VARCHAR | 마지막 node |
| raw_state | JSON | VDA5050 State 원본 |
| created_at | TIMESTAMP | 생성 시각 |

#### tb_rmf_task_poll_log 선택

운영 중 RMF `/tasks` 원본을 추적하고 싶다면 선택적으로 둔다.

| 컬럼 | 타입 | 설명 |
|---|---|---|
| log_id | BIGINT PK | AUTO_INCREMENT |
| order_id | VARCHAR FK | 대상 order |
| rmf_order_id | VARCHAR | RMF 식별자 |
| rmf_task_status | VARCHAR | RMF task 전체 상태 |
| raw_response | JSON | `/tasks` 응답 원본 |
| polled_at | TIMESTAMP | polling 시각 |

---

### 2.6 주요 인덱스

| 테이블 | 인덱스 컬럼 | 용도 |
|---|---|---|
| tb_order | (order_status) | 상태별 주문 조회 |
| tb_order | (rmf_order_id) | `/tasks` polling 결과 매핑 |
| tb_order | (robot_id, order_status) | Robot 상태와 활성 주문 정합성 확인 |
| tb_order | (order_type, order_status) | 주문 유형별 운영 현황 |
| tb_order_task_exec | (order_id, task_seq) | 주문 내 업무 task 순서 조회 |
| tb_order_task_exec | (order_id, task_status) | 주문별 task 상태 조회 |
| tb_order_task_exec | (cart_id, task_status) | 카트 기준 활성 task 역추적 |
| tb_order_rmf_phase_exec | (order_id, phase_seq) | 주문별 RMF phase 순서 조회 |
| tb_order_rmf_phase_exec | (rmf_order_id, rmf_phase_id) | `/tasks` phase upsert |
| tb_order_rmf_phase_exec | (order_id, phase_role) | MOVE/PICK/DROP phase 조회 |
| tb_rmf_task_mirror | (source_type, rmf_status) | RMF-native/UNKNOWN 활성 task 조회 |
| tb_rmf_task_mirror | (linked_order_id) | Backend Order와 mirror task 연결 |
| tb_rmf_task_mirror | (assigned_robot_id, rmf_status) | direct task 사전 검증 |
| tb_rmf_task_mirror | (marker_backend_order_id) | source marker 기반 역추적 |
| tb_node_reservation | (node_id, status) | 노드별 활성 예약 조회 |
| tb_node_reservation | (order_id, status) | 주문별 예약 해제 |
| tb_cart | (status, location_status) | 카트 운영 상태 조회 |
| tb_cart | (current_order_id) | 카트 활성 주문 조회 |
| tb_robot | (op_status, conn_status) | 로봇 운영 상태 조회 |

---

## 3. 상태 관리 체계

### 3.1 상태 저장 위치 매트릭스

| 대상 | 주 저장소 | 갱신 소스 |
|---|---|---|
| Order 상태 | `tb_order` | RMF `/tasks` task/phase polling, 운영자 수동 처리 |
| Task 실행 상태 | `tb_order_task_exec` | RMF `/tasks` phase polling |
| RMF phase 상태 | `tb_order_rmf_phase_exec` | RMF `/tasks` phase polling |
| RMF task mirror | `tb_rmf_task_mirror` | RMF `/tasks` 전체 polling 또는 변경분 polling |
| Robot 상태 | `tb_robot` | VDA5050 State |
| Robot 위치 | `tb_robot` | VDA5050 State |
| Cart 업무 상태 | `tb_cart` | Order 생성, RMF PICK/DROP phase 완료, cleanup |
| Cart 위치 | `tb_cart` | GPS/RTLS, cleanup, 운영자 보정 |
| Node 물리 점유 | `tb_node` | GPS/RTLS scheduler |
| Node 주문 예약 | `tb_node_reservation` | Order 생성, RMF PICK/DROP phase 완료, 취소/cleanup |

메모리 캐시는 필수 상태 저장소로 사용하지 않는다. 재시작 후에도 DB와 RMF `/tasks`, VDA5050 최신 State를 통해 복구 가능해야 한다.

---

### 3.2 Order 상태 전이 기준

#### 정상 흐름

```text
CREATED
  └─ Order 생성 및 리소스 예약 완료

DISPATCHED
  └─ OpenRMF 위임 성공, rmf_order_id 기록 완료

IN_PROGRESS
  └─ /tasks에서 하나 이상의 실행 phase가 UNDERWAY 또는 COMPLETED로 관측됨

DONE
  └─ /tasks 전체 status completed
  또는 마지막 업무 phase completed
```

#### 취소/수동 처리 흐름

```text
CREATED      → CANCELLED
DISPATCHED   → CANCELLED
IN_PROGRESS  → CANCELLED          조건: post-실행 취소, 후처리 필요 가능
IN_PROGRESS  → MANUAL_COMPLETE    조건: Robot ERROR/DOWN/MANUAL_OVERRIDE 등 운영자 개입
IN_PROGRESS  → MANUAL_FAIL        조건: Robot ERROR/DOWN/MANUAL_OVERRIDE 등 운영자 개입
MANUAL_*      → CLEANUP_DONE
CANCELLED     → CLEANUP_DONE       post-실행 취소인 경우
```

---

### 3.3 RMF `/tasks` phase → Backend 상태 매핑

#### RMF task 전체 상태 매핑

| RMF task status | Backend order_status | 처리 |
|---|---|---|
| queued / standby | DISPATCHED | 아직 실행 전 |
| underway / delayed | IN_PROGRESS | 실행 중 |
| completed | DONE | 마지막 정합성 확인 후 완료 |
| canceled / killed | CANCELLED | 취소/강제 종료 처리 |
| failed | MANUAL_FAIL 또는 CANCELLED | 운영 정책에 따라 분기 |

#### RMF phase 상태 매핑

| RMF phase status | Backend phase status | Backend task status |
|---|---|---|
| pending / standby | PENDING | PENDING |
| underway | UNDERWAY | IN_PROGRESS |
| completed | COMPLETED | DONE |
| canceled / killed | CANCELLED | CANCELLED |
| failed | FAILED | FAILED |
| unknown | UNKNOWN | 기존 상태 유지 후 경고 |

#### phase_role별 업무 처리

| phase_role | 완료 시 처리 |
|---|---|
| GO_TO_PICK | 연결된 MOVE task `DONE`, Order `IN_PROGRESS` 보장. Cart 상태는 변경하지 않음 |
| PICK_ACTION | PICK task `DONE`, PICK reservation `RELEASED`, Cart `IN_TRANSIT` |
| GO_TO_DROP | 연결된 MOVE task `DONE`, Order `IN_PROGRESS` 유지. Cart `IN_TRANSIT` 유지 |
| DROP_ACTION | DROP task `DONE`, DROP reservation `RELEASED`, Cart 배송이면 `IN_USE`, 반납이면 `IDLE`, Order 완료 가능 |
| MOVE | 해당 MOVE task `DONE` |
| WAYPOINT | 해당 WAYPOINT task `DONE` |
| CHARGE | 충전 task 상태 갱신 |

---

### 3.4 Order ↔ Robot 매핑 규칙

기본 연결키:

```text
Backend order_id ↔ rmf_order_id ↔ RMF task/phase
```

Robot 연결은 다음 순서로 확보한다.

1. OpenRMF dispatch 응답에서 robot_id가 있으면 즉시 기록한다.
2. `/tasks` 결과에 assigned robot 정보가 있으면 `tb_order.robot_id`를 보정한다.
3. VDA5050 State는 `robot_id` 기준으로 Robot 상태를 갱신하고, 활성 Order와 정합성을 확인한다.

VDA5050 State 수신 시 Order 진행을 직접 전이하지 않는다. 단, 다음 정합성 확인에는 사용한다.

```sql
SELECT *
FROM tb_order
WHERE robot_id = ?
  AND order_status IN ('DISPATCHED', 'IN_PROGRESS')
LIMIT 1;
```

---

### 3.5 Cart 상태 전이 규칙

#### CART_DELIVERY

배송은 “대기 중인 카트를 목적지로 보내 사용 상태로 만드는 흐름”이다.

```text
초기 조건:
  cart.status = IDLE
  cart.location_status = NODE_MAPPED
  cart.current_node_id = pickNode

Order 생성:
  cart.status = RESERVED
  cart.current_order_id = order_id

PICK_ACTION completed:
  cart.status = IN_TRANSIT

DROP_ACTION completed:
  cart.status = IN_USE
  cart.location_status = NODE_MAPPED
  cart.current_node_id = dropNode
  cart.current_order_id = null
```

#### CART_RETURN

반납은 “사용 중인 카트를 회수하여 보관/대기 상태로 돌리는 흐름”이다.

```text
초기 조건:
  cart.status = IN_USE
  cart.location_status = NODE_MAPPED
  cart.current_node_id = pickNode

Order 생성:
  cart.status = RESERVED
  cart.current_order_id = order_id

PICK_ACTION completed:
  cart.status = IN_TRANSIT

DROP_ACTION completed:
  cart.status = IDLE
  cart.location_status = NODE_MAPPED
  cart.current_node_id = returnNode
  cart.current_order_id = null
```

#### 공통 예외

| 상황 | 처리 |
|---|---|
| Pre-실행 취소 | `RESERVED → IDLE` 또는 원상복구 |
| Post-실행 취소 | Cart 실물 상태 불확실. 즉시 원상복구하지 않고 cleanup 대기 |
| MANUAL_COMPLETE | Order만 종결. Cart/Node는 cleanup에서 복구 |
| MANUAL_FAIL | Order 실패. Cart/Node는 cleanup에서 복구 |
| GPS 없음 | `location_status=UNKNOWN` |
| GPS는 있으나 node 매핑 실패 | `location_status=GPS_ONLY`, `current_node_id=null` |

---

### 3.6 Node 점유와 예약 분리

#### node_state — 물리 점유

```text
USABLE → INUSE   GPS/RTLS가 카트의 node 진입을 감지
INUSE → USABLE   GPS/RTLS가 카트의 node 이탈을 감지
*      → BLOCKED 운영자 차단
BLOCKED → USABLE 운영자 차단 해제
```

#### tb_node_reservation — 업무 예약

```text
NULL → ACTIVE      주문 생성 시
ACTIVE → RELEASED  PICK/DROP phase completed, pre-실행 취소, cleanup
```

중요 원칙:

```text
주문 생성/완료/취소는 node_state를 직접 변경하지 않는다.
node_state는 GPS/RTLS 또는 운영자 차단만 변경한다.
```

---


### 3.7 RMF-native Task 분류 및 처리 정책

#### 분류 기준

```text
RMF /tasks polling
  ↓
task별 source marker 확인
  ↓
Backend-managed 여부 판단
  ├─ BACKEND      → linked_order_id 기준으로 업무 Order 전이
  ├─ RMF_NATIVE  → mirror만 수행, 업무 리소스 변경 금지
  └─ UNKNOWN     → mirror만 수행, 운영자 확인 대상
```

#### Backend-managed 판정 조건

다음 중 하나를 만족하면 Backend-managed task로 본다.

```text
1. labels에 backend_order_id 또는 intg_order_id가 있고, tb_order와 매칭된다.
2. rmf_task_id가 tb_order.rmf_order_id와 매칭된다.
3. requester가 Backend 식별자이고, labels 또는 DB로 linked_order_id를 확정할 수 있다.
```

#### RMF-native 판정 조건

```text
1. Backend source marker가 없다.
2. tb_order.rmf_order_id와 매칭되지 않는다.
3. requester가 dashboard, rmf-web, external-client 등 Backend 외부 주체로 판단된다.
```

#### 기본 처리

| 구분 | 처리 |
|---|---|
| BACKEND | `/tasks` phase를 기준으로 업무 Order/Task/Cart/Reservation 전이 |
| RMF_NATIVE | `tb_rmf_task_mirror`에만 저장, 업무 리소스 변경 없음 |
| UNKNOWN | `tb_rmf_task_mirror`에 저장, 운영자 확인 대상 |

RMF-native Task는 다음을 수행하지 않는다.

```text
- tb_order 자동 생성
- tb_order_task_exec 자동 생성
- cart.status 변경
- cart.current_order_id 변경
- tb_node_reservation 생성/해제
- Backend 업무 Order 완료/실패 처리
```

### 3.8 RMF-native Task와 Robot 대상 제외 정책

Robot 제외 정책은 Backend가 OpenRMF에 어떤 방식으로 요청하는지에 따라 다르게 적용한다.

| Backend 요청 방식 | RMF-native Task 수행 robot 처리 | 정책 |
|---|---|---|
| Dispatch Task | 선제 제외하지 않음 | OpenRMF의 task allocation에 맡김 |
| Direct / Robot Task | 사전 검증 필요 | 대상 robot에 active RMF-native Task가 있으면 기본 거부 또는 운영자 확인 |
| Emergency Stop | 제한 없음 | 안전 제어이므로 허용 |
| Cancel / Kill | 제한 없음 | task 정리 목적이므로 허용 |
| Resume / Recovery | 제한 없음 | 복구 목적이므로 허용 |
| Monitoring | 제한 없음 | 관측만 수행 |

Direct / Robot Task 사전 검증 예시:

```sql
SELECT *
FROM tb_rmf_task_mirror
WHERE assigned_robot_id = :robotId
  AND source_type IN ('RMF_NATIVE', 'UNKNOWN')
  AND rmf_status NOT IN ('completed', 'canceled', 'killed', 'failed');
```

검증 결과가 존재할 때의 기본 정책:

```text
일반 direct task:
  - 기본 거부
  - 또는 운영자 confirm 후 강제 요청

emergency / cancel / resume / recovery:
  - 허용
```

Dispatch Task는 특정 robot을 Backend가 지정하지 않으므로, RMF-native Task가 있는 robot을 Backend가 별도로 제외하지 않는다. 다만 운영 화면에는 다음 정보를 표시할 수 있다.

```text
현재 외부 RMF Task가 실행 중인 robot이 있어 dispatch 배정 또는 시작이 지연될 수 있음.
```


## 4. 주요 유스케이스

## UC-1 주문 생성

### 목적

Backend가 Order를 생성하고, 업무 task row와 노드 예약을 만든다.

### 선행 조건

#### CART_DELIVERY

```text
pickNode:
  node_state = INUSE
  활성 reservation 없음
  cart.status = IDLE
  cart.location_status = NODE_MAPPED
  cart.current_node_id = pickNode

dropNode:
  node_state = USABLE
  활성 reservation 없음
```

#### CART_RETURN

```text
pickNode:
  node_state = INUSE
  활성 reservation 없음
  cart.status = IN_USE
  cart.location_status = NODE_MAPPED
  cart.current_node_id = pickNode

dropNode:
  node_state = USABLE
  활성 reservation 없음
```

### 정상 흐름

1. Order 생성 요청 수신
2. 대상 node, cart, 활성 reservation 검증
3. `tb_order` INSERT, `order_status=CREATED`
4. `tb_order_type_template` 조회
5. `tb_order_task_exec` INSERT, `task_status=PENDING`
   - CART_DELIVERY: MOVE→PICK→MOVE→DROP
   - CART_RETURN: MOVE→PICK→MOVE→DROP
   - DIRECT_MOVE: MOVE
6. `tb_node_reservation` INSERT, `status=ACTIVE`
7. `tb_cart` UPDATE
   - `status=RESERVED`
   - `current_order_id=order_id`
8. `tb_order_status_log` INSERT

### 후행 조건

```text
Order CREATED
Cart RESERVED
PICK/DROP reservation ACTIVE
node_state 변경 없음
```

---

## UC-2 OpenRMF Dispatch

### 목적

Backend가 생성한 Order를 OpenRMF에 위임하고 `rmf_order_id`를 기록한다.

### 선행 조건

```text
order_status = CREATED
reservation ACTIVE
cart.status = RESERVED
```

### 정상 흐름

1. `tb_order`, `tb_order_task_exec` 조회
2. OpenRMF용 task payload 구성
3. OpenRMF에 dispatch 요청
4. 응답에서 `rmf_order_id`, 가능한 경우 `robot_id` 수신
5. `tb_order` UPDATE
   - `rmf_order_id`
   - `robot_id`
   - `order_status=DISPATCHED`
   - `dispatched_at=now()`
6. `tb_order_status_log` INSERT
7. 이후 scheduler가 `/tasks/{rmf_order_id}` polling 시작


### Source marker 부여

Backend가 OpenRMF에 task를 생성할 때는 `requester`와 `labels`에 source marker를 포함한다.

권장 marker:

```text
requester = backend-fms

labels:
  source=BACKEND
  backend_order_id={tb_order.order_id}
  order_type={order_type}
  cart_id={cart_id}              # Cart 관련 Order인 경우
```

예시:

```json
{
  "type": "dispatch_task_request",
  "request": {
    "category": "compose",
    "description": {
      "category": "cart_delivery",
      "phases": []
    },
    "requester": "backend-fms",
    "labels": [
      "source=BACKEND",
      "backend_order_id=O-2026-001",
      "order_type=CART_DELIVERY",
      "cart_id=C-001"
    ]
  }
}
```

`labels`는 문자열 배열로 관리하되, Backend는 `key=value` 규칙으로 파싱한다. 가장 강한 연결키는 `backend_order_id`이며, `requester`는 보조 식별자로만 사용한다.


### Dispatch timeout 또는 명시적 실패

1. `tb_order.order_status=CANCELLED`
2. `tb_order_task_exec.task_status=CANCELLED`
3. `tb_node_reservation.status=RELEASED`
4. `tb_cart.status=IDLE` 또는 원래 상태로 복구
5. `tb_cart.current_order_id=null`
6. `tb_order_status_log` INSERT

---


### UC-2.2 Backend Direct / Robot Task 요청 정책

Backend가 특정 robot을 지정하여 OpenRMF에 direct/robot task를 요청하는 경우에는 RMF-native Task 점유 여부를 사전에 확인한다.

#### 선행 검증

```text
대상 robot_id에 대해 active RMF-native 또는 UNKNOWN task가 있는지 확인한다.
```

검증 쿼리 예시:

```sql
SELECT *
FROM tb_rmf_task_mirror
WHERE assigned_robot_id = :robotId
  AND source_type IN ('RMF_NATIVE', 'UNKNOWN')
  AND rmf_status NOT IN ('completed', 'canceled', 'killed', 'failed');
```

#### 처리 정책

| 결과 | 처리 |
|---|---|
| active RMF-native 없음 | direct/robot task 요청 가능 |
| active RMF-native 있음 | 기본 거부 또는 운영자 confirm 필요 |
| active UNKNOWN 있음 | 기본 거부. 운영자 확인 우선 |
| emergency/cancel/resume/recovery 계열 | 위 제한에서 제외 |

#### Direct Task source marker

Direct / Robot Task에도 dispatch와 동일한 source marker를 넣는다.

```json
{
  "type": "robot_task_request",
  "fleet": "FleetA",
  "robot": "R-001",
  "request": {
    "category": "compose",
    "description": {
      "category": "manual_direct_move",
      "phases": []
    },
    "requester": "backend-fms",
    "labels": [
      "source=BACKEND",
      "backend_order_id=O-2026-002",
      "command_type=DIRECT_MOVE"
    ]
  }
}
```


## UC-3 RMF `/tasks` polling → Order/Task/Cart 전이

### 목적

OpenRMF `/tasks` 응답의 task/phase 상태를 기준으로 Backend 업무 상태를 전이한다.

### 처리 주체

System Scheduler.

### 선행 조건

```text
order.rmf_order_id IS NOT NULL
order_status NOT IN terminal 상태
```

Terminal 상태:

```text
DONE
CANCELLED
MANUAL_COMPLETE
MANUAL_FAIL
CLEANUP_DONE
```

### 정상 흐름

1. OpenRMF `/tasks` 전체 목록 또는 활성 task 목록 조회
2. 각 task의 `requester`, `labels`, `rmf_task_id`를 기준으로 BACKEND / RMF_NATIVE / UNKNOWN 분류
3. 모든 task를 `tb_rmf_task_mirror`에 UPSERT
4. BACKEND로 분류되고 `linked_order_id`가 있는 task만 업무 전이 대상으로 선택
5. 해당 Order에 대해 RMF task 전체 status 파싱
6. RMF phase 목록 파싱
7. phase를 `phase_role`로 normalize
8. `tb_order_rmf_phase_exec` UPSERT
9. phase 상태 변화에 따라 `tb_order_task_exec` 전이
10. MOVE/PICK/DROP 완료 시 업무 task 상태 갱신, PICK/DROP 완료 시 reservation/cart 갱신
11. 마지막 업무 task 완료 시 `tb_order.order_status=DONE`
12. 상태 전이 로그 기록


### task source 분류

```text
labels.backend_order_id 또는 labels.intg_order_id 존재
  → tb_order와 매칭되면 BACKEND

rmf_task_id == tb_order.rmf_order_id
  → BACKEND

requester == backend-fms
  → linked_order_id 확인 가능하면 BACKEND, 아니면 UNKNOWN

그 외
  → RMF_NATIVE 또는 UNKNOWN
```

분류 결과별 처리:

| source_type | 처리 |
|---|---|
| BACKEND | 업무 Order/Task/Cart/Reservation 전이 |
| RMF_NATIVE | `tb_rmf_task_mirror`만 갱신 |
| UNKNOWN | `tb_rmf_task_mirror`만 갱신, 운영자 확인 대상 |


### phase normalize 예시

```text
RMF phase name/category/description 분석
  ├─ go_to_pick, move_to_pick, place=pickNode     → GO_TO_PICK  → MOVE task
  ├─ perform_action pick, category=pick           → PICK_ACTION → PICK task
  ├─ go_to_drop, move_to_drop, place=dropNode     → GO_TO_DROP  → MOVE task
  ├─ perform_action drop, category=drop           → DROP_ACTION → DROP task
  └─ go_to_place, move, targetNode                → MOVE        → MOVE task
```

### Order 시작 감지

다음 중 하나가 관측되면 `DISPATCHED → IN_PROGRESS`로 전이한다.

```text
/tasks 전체 status = underway 또는 delayed
또는
임의 MOVE/PICK/DROP phase status = underway/completed
```


### MOVE phase completed 처리

조건:

```text
phase_role IN (GO_TO_PICK, GO_TO_DROP, MOVE)
rmf_phase_status = COMPLETED
관련 MOVE task_status != DONE
```

처리:

```text
1. tb_order_task_exec(MOVE).task_status = DONE
2. tb_order_task_exec(MOVE).completed_at = now()
3. detection_method = RMF_PHASE
4. Cart 상태는 변경하지 않음
5. Node reservation은 변경하지 않음
6. task_exec_log INSERT
```

MOVE task는 이동 완료 이력과 KPI를 남기기 위한 업무 task이다. Cart 상태 전이와 reservation 해제는 PICK_ACTION / DROP_ACTION 완료 시점에만 수행한다.

### PICK_ACTION completed 처리

조건:

```text
phase_role = PICK_ACTION
rmf_phase_status = COMPLETED
관련 PICK task_status != DONE
```

처리:

```text
1. tb_order_task_exec(PICK).task_status = DONE
2. tb_order_task_exec(PICK).completed_at = now()
3. detection_method = RMF_PHASE
4. PICK reservation RELEASED
5. cart.status = IN_TRANSIT
6. task_exec_log INSERT
```

### DROP_ACTION completed 처리

조건:

```text
phase_role = DROP_ACTION
rmf_phase_status = COMPLETED
관련 DROP task_status != DONE
```

처리:

```text
1. tb_order_task_exec(DROP).task_status = DONE
2. tb_order_task_exec(DROP).completed_at = now()
3. detection_method = RMF_PHASE
4. DROP reservation RELEASED
5. order_type에 따라 cart.status 전이
   - CART_DELIVERY: IN_USE
   - CART_RETURN: IDLE
6. cart.location_status = NODE_MAPPED
7. cart.current_node_id = dropNode
8. cart.current_order_id = null
9. 모든 업무 task 완료 시 tb_order.order_status = DONE
10. task_exec_log/order_status_log INSERT
```

### RMF task completed 보정

`/tasks` 전체 status가 `completed`인데 일부 phase가 누락되었거나 parse 실패한 경우:

```text
1. 마지막 업무 task까지 완료된 것으로 볼 수 있는지 검사
2. phase 정보가 충분하지 않으면 raw_response 저장 후 경고
3. 정책에 따라 다음 중 하나 수행
   a. RMF_TASK_TERMINAL 기준으로 완료 보정
   b. 운영자 확인 필요 상태로 알림
```

권장 기본값:

```text
MOVE/PICK/DROP phase가 명확하지 않으면 자동으로 reservation/cart를 최종 처리하지 않는다.
운영자 확인 또는 watchdog 보정 대상으로 둔다.
```

---

## UC-4 VDA5050 State 수신 → Robot 상태 갱신

### 목적

Robot이 보낸 VDA5050 State를 기준으로 Robot의 최신 상태와 위치를 갱신한다.

### 정상 흐름

1. VDA5050 State 수신
2. `robot_id` 추출
3. `errors`, `operating_mode`, `driving` 기반 `op_status` 판정
4. `tb_robot` UPDATE
   - `op_status`
   - `conn_status=ONLINE`
   - `operating_mode`
   - `battery_pct`
   - `is_charging`
   - `pos_x/y/theta`
   - `last_node_id`
   - `last_heartbeat_at`
5. `tb_robot_state_log` INSERT
6. 활성 Order와 정합성 확인

### Order 상태 전이와의 관계

VDA5050 State는 기본적으로 Order/Task 상태를 직접 전이하지 않는다.

단, 다음 경우 보조 판단에 사용한다.

| 상황 | VDA5050 State 사용 방식 |
|---|---|
| `/tasks` phase 누락 | 최근 State를 이용해 WATCHDOG 또는 INFERRED 보정 후보 판단 |
| Robot ERROR 발생 | Order는 유지하고 운영자 알림 |
| MANUAL 전환 | Post-실행 운영자 개입 가능 상태로 판단 |
| heartbeat 미수신 | Robot CONN_LOST/DOWN 처리, 활성 Order 알림 |
| `/tasks`와 Robot 상태 불일치 | 경고 로그 및 운영자 알림 |

---

## UC-5 로봇 ERROR 감지

### 선행 조건

```text
VDA5050 State.errors not empty
```

### 정상 흐름

1. `tb_robot.op_status=ERROR`
2. `tb_robot_state_log` INSERT
3. 해당 robot의 활성 Order 조회
4. Order 상태는 자동 FAILED 처리하지 않음
5. reservation 유지
6. 운영자 알림

### 원칙

```text
Robot ERROR는 Order 실패와 동일하지 않다.
Order는 IN_PROGRESS 상태를 유지하고, 운영자 판단을 기다린다.
```

---

## UC-6 로봇 복구 → 자연 재개

### 선행 조건

```text
robot.op_status IN (ERROR, MANUAL_OVERRIDE, DOWN)
활성 order 존재
```

### 정상 흐름

1. 현장 조치 후 Robot이 State 재발신
2. `errors=[]`, `operating_mode=AUTOMATIC` 확인
3. `tb_robot.op_status`를 `IDLE` 또는 `RUN`으로 갱신
4. OpenRMF가 task를 계속 진행
5. Backend는 이후 `/tasks` phase 변화를 통해 Order/Task를 전이

### 원칙

```text
Backend는 복구 시 Order를 임의로 진행시키지 않는다.
Order 진행은 다시 /tasks phase polling 결과를 따른다.
```

---

## UC-7 주문 취소

### 7.1 Pre-실행 취소

#### 조건

```text
order_status IN (CREATED, DISPATCHED)
PICK_ACTION이 아직 UNDERWAY/COMPLETED가 아님
cart.status = RESERVED
```

#### 처리

1. RMF task가 있으면 OpenRMF cancel/delete 요청
2. `tb_order.order_status=CANCELLED`
3. `tb_order_task_exec.task_status=CANCELLED`
4. `tb_node_reservation.status=RELEASED`
5. `tb_cart.status` 원상복구
   - CART_DELIVERY: IDLE
   - CART_RETURN: IN_USE
6. `tb_cart.current_order_id=null`
7. 로그 기록

### 7.2 Post-실행 취소

#### 조건

```text
order_status = IN_PROGRESS
PICK_ACTION이 이미 시작 또는 완료됨
```

#### 처리

1. OpenRMF cancel/delete 요청
2. `tb_order.order_status=CANCELLED`
3. 진행 중/미완료 task를 `CANCELLED` 처리
4. Cart/Node 실물 상태는 즉시 확정하지 않음
5. reservation은 cleanup까지 유지하는 것을 기본값으로 함
6. 후처리 대상 목록에 노출

### 원칙

```text
Pre-실행 취소는 즉시 리소스 복구 가능하다.
Post-실행 취소는 실물 위치가 불확실하므로 cleanup을 통해 복구한다.
```

---

## UC-8 운영자 수동 처리

### 8.1 MANUAL_COMPLETE

#### 사용 조건

```text
order_status = IN_PROGRESS
robot.op_status IN (ERROR, DOWN, MANUAL_OVERRIDE)
운영자가 실물 조치 완료를 확인
```

#### 처리

1. 필요 시 OpenRMF cancel/delete 요청
2. `tb_order.order_status=MANUAL_COMPLETE`
3. 미완료 task는 `CANCELLED` 또는 `DONE` 중 운영 정책에 따라 처리
4. Cart/Node 상태는 즉시 확정하지 않음
5. cleanup 대기

### 8.2 MANUAL_FAIL

#### 사용 조건

```text
order_status = IN_PROGRESS
robot.op_status IN (ERROR, DOWN, MANUAL_OVERRIDE)
운영자가 주문 실패로 판단
```

#### 처리

1. 필요 시 OpenRMF cancel/delete 요청
2. `tb_order.order_status=MANUAL_FAIL`
3. 미완료 task는 `FAILED`
4. 실패 사유 기록
5. cleanup 대기

---

## UC-9 후처리 Cleanup

### 목적

수동 완료, 수동 실패, post-실행 취소 이후 Cart/Node/Reservation 상태를 실물 기준으로 복구한다.

### 선행 조건

```text
order_status IN (MANUAL_COMPLETE, MANUAL_FAIL, CANCELLED)
completed_at IS NOT NULL
```

단, `CANCELLED`는 post-실행 취소인 경우에만 cleanup 대상이다.

### 정상 흐름

1. 관련 cart 조회
2. cart GPS/RTLS 위치 조회
3. map의 node 목록 조회
4. GPS와 가장 가까운 node 계산
5. 거리 임계값 기준으로 위치 상태 결정
6. cart 상태 보정
7. 활성 reservation RELEASED
8. `tb_order.order_status=CLEANUP_DONE`
9. 로그 기록

### 위치 보정 규칙

| 조건 | 처리 |
|---|---|
| GPS 있음 + nearest node 임계값 이내 | `location_status=NODE_MAPPED`, `current_node_id=nearestNode` |
| GPS 있음 + nearest node 임계값 초과 | `location_status=GPS_ONLY`, `current_node_id=null` |
| GPS 없음 | `location_status=UNKNOWN`, `current_node_id=null` |

### Cart 상태 보정 규칙

| order_type | cleanup 후 기본 cart.status |
|---|---|
| CART_DELIVERY | IN_USE |
| CART_RETURN | IDLE |
| 알 수 없음 | 운영자 지정 또는 MISSING |

---

## UC-10 OpenRMF `/tasks` 정합성 체크

본 문서에서는 `/tasks` phase가 Order/Task 진행의 primary source이므로, 정합성 체크의 의미는 다음으로 바뀐다.

### 체크 대상

| 항목 | 설명 |
|---|---|
| RMF task terminal 여부 | completed/canceled/failed인데 Backend가 중간 상태에 머무는지 |
| phase 누락 | MOVE/PICK/DROP phase가 예상과 다르게 없거나 이름 매핑 실패 |
| phase 역행 | completed였던 phase가 다시 underway/pending으로 보이는지 |
| robot_id 불일치 | Backend order.robot_id와 RMF assigned robot 불일치 |
| Robot 상태 불일치 | RMF는 underway인데 Robot은 ERROR/DOWN/CONN_LOST |

### 처리 정책

| 상황 | 처리 |
|---|---|
| 일시적 불일치 | grace period 적용 |
| terminal 상태 불일치 | 경고 로그 + 운영자 알림 |
| phase 매핑 실패 | raw_response 저장 + phase mapping rule 점검 알림 |
| robot_id 불일치 | 자동 갱신하지 않고 경고. 운영자 확인 필요 |
| Robot ERROR/DOWN | Order 자동 실패 처리 금지. 운영자 판단 대기 |

---

## UC-11 Task 완료 Watchdog

### 목적

RMF `/tasks` phase polling 누락, phase parse 실패, 일시적 네트워크 장애 등으로 Backend task가 중간 상태에 머무르는 상황을 감지한다.

### 기존 초안과의 차이

기존 구조에서는 VDA5050 actionState FINISHED 누락을 보정하기 위한 Watchdog 성격이 강했다.

변경 후 구조에서는 다음을 보정한다.

```text
1. /tasks polling 실패
2. /tasks phase parse 실패
3. RMF task completed이나 phase 일부가 Backend에 반영되지 않은 경우
4. RMF와 VDA5050/GPS 간 불일치
```

### 정상 흐름

1. 오래된 `IN_PROGRESS` task 조회
2. 최근 `/tasks` poll log 또는 현재 `/tasks` 재조회
3. `tb_order_rmf_phase_exec` 상태 확인
4. Robot 최신 State 확인
5. Cart GPS/RTLS 확인
6. 보정 가능하면 `detection_method=WATCHDOG`으로 전이
7. 보정 불가능하면 운영자 알림

### 자동 보정 허용 기준

| 기준 | 자동 보정 가능 여부 |
|---|---|
| `/tasks` phase completed 명확 | 가능 |
| `/tasks` task completed + phase 일부 누락 | 제한적 가능. 정책 필요 |
| Robot State만으로 추론 | 기본 비권장. 운영자 확인 또는 INFERRED로 별도 표시 |
| GPS만으로 추론 | 기본 비권장. cleanup 또는 운영자 확인 필요 |
| Robot ERROR/DOWN | 자동 완료 금지 |

---


## UC-12 RMF-native Task 발견 및 처리

### 목적

Backend를 거치지 않고 OpenRMF에서 생성된 task를 업무 Order와 분리하여 관측하고, Backend 업무 리소스 정합성을 보호한다.

### 발생 경로

```text
- OpenRMF Dashboard에서 직접 생성한 task
- 외부 RMF Client가 생성한 task
- RMF 내부 테스트/운영 task
- Backend source marker 없이 생성된 task
```

### 정상 흐름

1. Scheduler가 `/tasks` 전체 목록 또는 변경분 조회
2. task별 source marker 확인
3. `tb_order.rmf_order_id`와 매칭 시도
4. 매칭 실패 시 RMF_NATIVE 또는 UNKNOWN으로 분류
5. `tb_rmf_task_mirror` UPSERT
6. 운영 화면에 "외부 RMF Task"로 표시
7. Cart/Node/Order 업무 리소스는 변경하지 않음

### source_type별 처리

| source_type | 처리 |
|---|---|
| BACKEND | 기존 UC-3 흐름으로 Order/Task 전이 |
| RMF_NATIVE | mirror 저장, 운영자 표시, 업무 리소스 변경 없음 |
| UNKNOWN | mirror 저장, 운영자 확인 필요, 업무 리소스 변경 없음 |

### RMF-native Task의 robot 점유 해석

RMF-native Task가 특정 robot에 배정되어 있어도 Backend dispatch 요청에서 해당 robot을 선제 제외하지 않는다.

```text
Backend dispatch:
  OpenRMF가 task allocation 수행
  Backend는 robot 제외 판단하지 않음

Backend direct/robot task:
  Backend가 특정 robot을 지정
  active RMF-native/UNKNOWN task가 있으면 기본 거부 또는 운영자 confirm 필요
```

### Adopt 정책

RMF-native Task는 자동으로 Backend Order로 편입하지 않는다.

운영자 수동 Adopt를 고려할 수 있으나, 이때는 최소한 다음 정보가 필요하다.

```text
- order_type
- cart_id
- pick_node
- drop_node 또는 target_node
- 현재 phase/진행 상태
- reservation 처리 정책
- cleanup 필요 여부
```

Adopt는 별도 설계 확정 후 구현한다. 본 문서의 기본 정책은 다음이다.

```text
RMF-native Task:
  업무 Order 자동 변환 금지
  mirror 저장 및 운영자 표시만 수행
```

### Cancel 정책

운영자가 RMF-native Task를 취소해야 한다고 판단한 경우, OpenRMF cancel/delete를 호출할 수 있다.

취소 시에도 Backend 업무 리소스는 변경하지 않는다.

```text
RMF-native cancel:
  tb_rmf_task_mirror.rmf_status 갱신
  tb_order 변경 없음
  tb_cart 변경 없음
  tb_node_reservation 변경 없음
```


## 5. 허용된 상태 전이

### 5.1 order_status

```text
정상 흐름:
CREATED → DISPATCHED → IN_PROGRESS → DONE

Pre-실행 취소:
CREATED    → CANCELLED
DISPATCHED → CANCELLED

Post-실행 운영자 개입:
IN_PROGRESS → MANUAL_COMPLETE
IN_PROGRESS → MANUAL_FAIL
IN_PROGRESS → CANCELLED

후처리 완료:
MANUAL_COMPLETE → CLEANUP_DONE
MANUAL_FAIL     → CLEANUP_DONE
CANCELLED       → CLEANUP_DONE  (post-실행 취소만)
```

### 5.2 task_status

```text
PENDING → IN_PROGRESS → DONE  (MOVE/PICK/DROP/WAYPOINT/CHARGE 공통)
PENDING → CANCELLED
IN_PROGRESS → CANCELLED
IN_PROGRESS → FAILED
IN_PROGRESS → DONE       (RMF_PHASE / WATCHDOG / OPERATOR)
```

### 5.3 rmf_phase_status

```text
PENDING → UNDERWAY → COMPLETED
PENDING → CANCELLED
UNDERWAY → CANCELLED
UNDERWAY → FAILED
UNKNOWN → PENDING/UNDERWAY/COMPLETED  (재조회 후 보정)
```

### 5.4 robot.op_status

```text
정상:
IDLE ⇄ RUN

에러:
IDLE/RUN → ERROR
ERROR → IDLE/RUN
ERROR → MANUAL_OVERRIDE  (errors 해소 후 MANUAL 유지)

수동:
IDLE/RUN → MANUAL_OVERRIDE
MANUAL_OVERRIDE → IDLE/RUN
MANUAL_OVERRIDE → ERROR

연결:
* → DOWN 또는 CONN_LOST
```

### 5.5 cart.status

```text
배송 CART_DELIVERY:
IDLE → RESERVED → IN_TRANSIT → IN_USE

반납 CART_RETURN:
IN_USE → RESERVED → IN_TRANSIT → IDLE

Pre-실행 취소:
RESERVED → 원상복구

Post-실행 취소/수동 처리:
현재 상태 유지 → cleanup에서 보정

위치 불명:
* → MISSING  (운영 정책에 따라)
```

### 5.6 node_state

```text
USABLE → INUSE    GPS/RTLS가 카트 진입 감지
INUSE → USABLE    GPS/RTLS가 카트 이탈 감지
* → BLOCKED       운영자 차단
BLOCKED → USABLE  운영자 차단 해제
```

### 5.7 node_reservation.status

```text
NULL → ACTIVE      Order 생성
ACTIVE → RELEASED  PICK/DROP phase completed
ACTIVE → RELEASED  Pre-실행 취소
ACTIVE → RELEASED  Cleanup
```

---

## 6. 구현 기준

### 6.1 `/tasks` phase polling 주기

권장 초기값:

```text
활성 order 존재 시: 1~3초
대기 order만 존재 시: 5~10초
장애/재시도 시: exponential backoff
```

운영 중 RMF 부하와 상태 반영 지연 허용치를 보고 조정한다.

### 6.2 idempotency

Polling 기반 처리는 같은 phase 상태를 여러 번 볼 수 있으므로 모든 전이는 idempotent해야 한다.

예시:

```sql
UPDATE tb_order_task_exec
SET task_status = 'DONE', completed_at = COALESCE(completed_at, NOW())
WHERE exec_id = ?
  AND task_status != 'DONE';
```

reservation 해제도 중복 호출에 안전해야 한다.

```sql
UPDATE tb_node_reservation
SET status = 'RELEASED', released_at = COALESCE(released_at, NOW())
WHERE order_id = ?
  AND reservation_type = 'PICK'
  AND status = 'ACTIVE';
```

### 6.3 transaction boundary

권장 트랜잭션 단위:

| 작업 | 트랜잭션 |
|---|---|
| Order 생성 + reservation + cart RESERVED | 단일 트랜잭션 |
| Dispatch 성공 후 rmf_order_id 기록 | 단일 트랜잭션 |
| 하나의 phase completed 처리 | 단일 트랜잭션 |
| Robot State 갱신 | Order 전이와 분리된 트랜잭션 |
| Cleanup | 단일 트랜잭션 |

Robot State 갱신 실패가 Order phase 전이를 막지 않도록 분리한다.

### 6.4 phase mapping rule 관리

RMF `/tasks` 응답 구조나 phase 이름은 task 구성 방식에 따라 달라질 수 있다.

따라서 phase role 매핑은 코드 상수로 박기보다 설정화하는 것을 권장한다.

예시:

```text
phase_role_mapping:
  MOVE:
    category: go_to_place
    target_node_role: generic

  PICK_ACTION:
    category: pick
    action_type: pick
    name_contains: ["pick"]

  DROP_ACTION:
    category: drop
    action_type: drop
    name_contains: ["drop"]

  GO_TO_PICK:
    category: go_to_place
    target_node_role: pick

  GO_TO_DROP:
    category: go_to_place
    target_node_role: drop
```


### 6.5 source marker 작성 규칙

Backend가 생성하는 모든 RMF task에는 다음 marker를 넣는다.

```text
requester:
  backend-fms

labels:
  source=BACKEND
  backend_order_id={order_id}
  order_type={order_type}
  cart_id={cart_id}                # Cart 관련 task인 경우
  command_type={command_type}      # direct/manual command인 경우
```

권장 규칙:

```text
- `backend_order_id`는 필수
- `source=BACKEND`는 필수
- `requester`는 보조 식별자
- labels는 key=value 문자열로 통일
- marker 누락 task는 Backend-managed로 자동 확정하지 않음
```

### 6.6 RMF task mirror upsert 기준

`tb_rmf_task_mirror`는 polling마다 idempotent하게 upsert한다.

예시:

```sql
INSERT INTO tb_rmf_task_mirror (
    rmf_task_id,
    source_type,
    linked_order_id,
    requester,
    labels_json,
    rmf_status,
    assigned_fleet,
    assigned_robot_id,
    phase_summary_json,
    raw_task_json,
    first_seen_at,
    last_seen_at
)
VALUES (...)
ON DUPLICATE KEY UPDATE
    source_type = VALUES(source_type),
    linked_order_id = VALUES(linked_order_id),
    requester = VALUES(requester),
    labels_json = VALUES(labels_json),
    rmf_status = VALUES(rmf_status),
    assigned_fleet = VALUES(assigned_fleet),
    assigned_robot_id = VALUES(assigned_robot_id),
    phase_summary_json = VALUES(phase_summary_json),
    raw_task_json = VALUES(raw_task_json),
    last_seen_at = VALUES(last_seen_at);
```

Terminal status 최초 감지 시에는 `terminal_at`을 한 번만 기록한다.

```sql
UPDATE tb_rmf_task_mirror
SET terminal_at = COALESCE(terminal_at, NOW())
WHERE rmf_task_id = ?
  AND rmf_status IN ('completed', 'canceled', 'killed', 'failed');
```

### 6.7 Dispatch / Direct 요청 정책

| 요청 종류 | Backend 사전 robot 제외 | 이유 |
|---|---|---|
| Dispatch Task | 하지 않음 | OpenRMF가 allocation 판단 |
| Direct / Robot Task | 수행 | Backend가 특정 robot을 지정하므로 충돌 방지 필요 |
| Emergency Stop | 하지 않음 | 안전 제어 |
| Cancel / Kill | 하지 않음 | 정리 제어 |
| Resume / Recovery | 하지 않음 | 복구 제어 |

Direct 요청 사전 검증은 `tb_rmf_task_mirror` 기준으로 수행한다.

```text
대상 robot에 active RMF_NATIVE/UNKNOWN task 존재:
  일반 direct task → 거부 또는 운영자 confirm
  emergency/cancel/resume/recovery → 허용
```


### 6.8 장애 시 기본 원칙

| 장애 | 기본 처리 |
|---|---|
| `/tasks` 조회 실패 | 기존 상태 유지, retry, 임계 초과 시 알림 |
| phase parse 실패 | raw 저장, 상태 전이 보류 |
| Robot ERROR | Order 자동 실패 금지 |
| Robot CONN_LOST | Order 자동 실패 금지, 운영자 알림 |
| GPS 누락 | Cart 위치 UNKNOWN, 자동 신규 배정 제외 |
| reservation 불일치 | 자동 복구보다 경고 우선 |

---

## 7. 예시 시나리오

### 7.1 CART_DELIVERY 정상 흐름

#### 초기 상태

```text
cart C-001:
  status = IDLE
  location_status = NODE_MAPPED
  current_node_id = N-001

pickNode N-001:
  node_state = INUSE
  active reservation 없음

dropNode N-002:
  node_state = USABLE
  active reservation 없음
```

#### Order 생성

```text
tb_order:
  order_id = O-001
  order_type = CART_DELIVERY
  order_status = CREATED

tb_order_task_exec:
  E-001 MOVE target=N-001 C-001 PENDING
  E-002 PICK N-001 C-001 PENDING
  E-003 MOVE target=N-002 C-001 PENDING
  E-004 DROP N-002 C-001 PENDING

tb_node_reservation:
  N-001 PICK ACTIVE
  N-002 DROP ACTIVE

tb_cart:
  C-001 RESERVED
  current_order_id = O-001
```

#### Dispatch 성공

```text
tb_order:
  rmf_order_id = rmf-task-abc
  robot_id = R-001
  order_status = DISPATCHED
```

#### `/tasks` phase

```text
GO_TO_PICK   COMPLETED
PICK_ACTION  COMPLETED
GO_TO_DROP   UNDERWAY
DROP_ACTION  PENDING
```

Backend 처리:

```text
MOVE to pickNode task DONE
PICK task DONE
PICK reservation RELEASED
cart C-001 IN_TRANSIT
order O-001 IN_PROGRESS
```

#### 최종 `/tasks` phase

```text
GO_TO_PICK   COMPLETED
PICK_ACTION  COMPLETED
GO_TO_DROP   COMPLETED
DROP_ACTION  COMPLETED
```

Backend 처리:

```text
MOVE to dropNode task DONE
DROP task DONE
DROP reservation RELEASED
cart C-001 IN_USE
cart.current_node_id = N-002
cart.current_order_id = null
order O-001 DONE
```

---

### 7.2 CART_RETURN 정상 흐름

#### 초기 상태

```text
cart C-002:
  status = IN_USE
  location_status = NODE_MAPPED
  current_node_id = N-010

returnNode N-020:
  node_state = USABLE
  active reservation 없음
```

#### Order 생성

```text
order_type = CART_RETURN
cart C-002 RESERVED
current_order_id = O-002
```

#### GO_TO_PICK + PICK_ACTION completed

```text
MOVE to pickNode task DONE
PICK task DONE
cart C-002 IN_TRANSIT
PICK reservation RELEASED
```

#### GO_TO_DROP + DROP_ACTION completed

```text
MOVE to returnNode task DONE
DROP task DONE
cart C-002 IDLE
cart.current_node_id = N-020
cart.current_order_id = null
DROP reservation RELEASED
order O-002 DONE
```

---

### 7.3 Robot ERROR 발생

```text
/tasks:
  order O-003 underway

VDA5050 State:
  robot_id = R-003
  errors not empty
```

Backend 처리:

```text
tb_robot.op_status = ERROR
tb_order.order_status 유지
reservation 유지
cart.status 유지
운영자 알림
```

원칙:

```text
Robot ERROR만으로 Order를 FAILED 처리하지 않는다.
```

---

### 7.4 `/tasks` completed인데 DROP phase parse 실패

```text
/tasks 전체 status = completed
phase 목록에서 DROP_ACTION 식별 실패
```

Backend 처리 권장:

```text
1. raw_response 저장
2. phase mapping 실패 경고
3. 자동 cart/drop reservation 완료 처리 보류
4. 운영자 확인 또는 watchdog 정책으로 보정
```

운영 안정성이 확인된 후에는 `RMF_TASK_TERMINAL` 보정 정책을 완화 적용할 수 있다.

---



### 7.5 DIRECT_MOVE 정상 흐름

#### 초기 상태

```text
order_type = DIRECT_MOVE
targetNode = N-050
cart_id = null
```

#### Order 생성

```text
tb_order:
  order_id = O-005
  order_type = DIRECT_MOVE
  order_status = CREATED

tb_order_task_exec:
  E-010 MOVE target=N-050 PENDING
```

#### `/tasks` phase

```text
MOVE COMPLETED
```

Backend 처리:

```text
MOVE task DONE
order O-005 DONE
cart 상태 변경 없음
node reservation 변경 없음
```

---

### 7.6 RMF-native Task 관측

#### 상황

```text
OpenRMF Dashboard에서 운영자가 go_to_place task를 직접 생성
Backend source marker 없음
```

#### `/tasks` polling 결과

```text
rmf_task_id = rmf-task-external-001
requester = dashboard
labels = []
status = underway
assigned_robot_id = R-010
```

#### Backend 처리

```text
tb_rmf_task_mirror:
  rmf_task_id = rmf-task-external-001
  source_type = RMF_NATIVE
  linked_order_id = null
  rmf_status = underway
  assigned_robot_id = R-010

tb_order:
  변경 없음

tb_cart:
  변경 없음

tb_node_reservation:
  변경 없음
```

운영 표시:

```text
R-010: 외부 RMF Task 수행 중
Backend 업무 Order와 연결되지 않음
```

#### Backend dispatch 요청이 들어오는 경우

```text
Backend는 R-010을 선제 제외하지 않음
OpenRMF가 task allocation에서 판단
```

#### Backend direct task 요청이 R-010으로 들어오는 경우

```text
active RMF_NATIVE task 존재
→ 기본 거부 또는 운영자 confirm 필요
```


## 8. 설계 결론

본 설계에서 `/tasks`는 단순 정합성 확인용이 아니라 **Order/Task 논리 진행의 primary source**이다.

단, `/tasks`는 업무 phase의 논리 상태를 알려줄 뿐, Robot의 실제 상태와 Cart의 물리 위치를 완전히 대체하지 않는다.

최종 역할 분담은 다음과 같다.

```text
OpenRMF /tasks
  → Order/Task/Phase가 어디까지 진행됐는가?
  → MOVE/PICK/DROP 업무 task 완료 여부는 무엇인가?

VDA5050 State
  → Robot이 실제로 어떤 상태인가?
  → ERROR/MANUAL/DOWN/위치/heartbeat는 정상인가?

GPS/RTLS
  → Cart가 실제로 어느 node에 있는가?
  → Node가 물리적으로 점유되어 있는가?

Backend DB
  → 업무 Order, Task, Cart 상태, Node 예약, 이력, 후처리 상태의 저장소
```


RMF-native Task는 Backend 업무 Order와 분리한다.

```text
Backend-managed Task
  → source marker 또는 rmf_order_id로 tb_order와 연결
  → /tasks phase 기반 업무 전이 수행

RMF-native Task
  → tb_rmf_task_mirror에만 저장
  → 업무 Order 자동 생성 금지
  → cart/node reservation 변경 금지
  → 운영 화면에 외부 RMF Task로 표시

UNKNOWN Task
  → RMF-native와 동일하게 보수 처리
  → 운영자 확인 대상
```

Robot 대상 제외 정책은 요청 방식별로 분리한다.

```text
Dispatch Task:
  Backend가 robot을 선제 제외하지 않음
  OpenRMF allocation에 맡김

Direct / Robot Task:
  대상 robot에 active RMF-native/UNKNOWN task가 있으면 기본 거부 또는 운영자 confirm

Emergency / Cancel / Resume:
  안전·정리·복구 목적이므로 제한하지 않음
```



MOVE는 업무 Task로 관리한다.

```text
CART_DELIVERY:
  MOVE to pickNode → PICK → MOVE to dropNode → DROP

CART_RETURN:
  MOVE to pickNode → PICK → MOVE to returnNode → DROP

DIRECT_MOVE:
  MOVE to targetNode
```

GO_TO_PICK, GO_TO_DROP 등 RMF 이동 phase는 각각 MOVE task와 연결한다. MOVE 완료는 이동 이력과 KPI를 갱신하지만, Cart 상태 전이와 Node reservation 해제는 PICK/DROP action 완료 시점에만 수행한다.

Cart의 배송/반납 상태는 `cart.status`에 직접 저장하지 않는다.

```text
배송 중 = cart.status IN (RESERVED, IN_TRANSIT) + active_order.order_type = CART_DELIVERY
반납 중 = cart.status IN (RESERVED, IN_TRANSIT) + active_order.order_type = CART_RETURN
```

이 구조는 다음 장점을 가진다.

1. OpenRMF 위임 구조와 자연스럽게 맞는다.
2. MOVE/PICK/DROP phase 완료를 Backend가 직접 VDA5050 actionState로 해석하지 않아도 된다.
3. Cart 상태는 단순하게 유지하면서도 화면/API에서는 배송/반납 상태를 명확히 표현할 수 있다.
4. Robot 장애와 Order 실패를 분리해 운영자 판단 여지를 남긴다.
5. Node 물리 점유와 업무 예약을 분리해 실물 상태와 업무 상태의 충돌을 줄인다.