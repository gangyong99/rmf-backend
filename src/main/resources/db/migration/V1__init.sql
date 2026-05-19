SET NAMES utf8mb4;
SET FOREIGN_KEY_CHECKS = 1;

-- =====================================================
-- Reference tables (map / node / robot / cart)
-- =====================================================

CREATE TABLE tb_node (
    node_id       VARCHAR(40)  NOT NULL,
    map_id        VARCHAR(40)  NULL,
    node_name     VARCHAR(64)  NULL,
    node_type     VARCHAR(16)  NOT NULL DEFAULT 'NORMAL',
    node_state    VARCHAR(16)  NOT NULL DEFAULT 'USABLE',
    pos_x         DECIMAL(12,4) NULL,
    pos_y         DECIMAL(12,4) NULL,
    enabled       TINYINT(1)   NOT NULL DEFAULT 1,
    created_at    DATETIME(3)  NOT NULL,
    updated_at    DATETIME(3)  NOT NULL,
    PRIMARY KEY (node_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE tb_robot (
    robot_id            VARCHAR(40)  NOT NULL,
    robot_type_id       VARCHAR(40)  NULL,
    robot_name          VARCHAR(64)  NULL,
    serial_number       VARCHAR(64)  NULL,
    fleet_name          VARCHAR(64)  NULL,
    op_status           VARCHAR(32)  NOT NULL DEFAULT 'IDLE',
    conn_status         VARCHAR(16)  NOT NULL DEFAULT 'ONLINE',
    operating_mode      VARCHAR(32)  NULL,
    battery_pct         DECIMAL(5,2) NULL,
    is_charging         TINYINT(1)   NOT NULL DEFAULT 0,
    pos_x               DECIMAL(12,4) NULL,
    pos_y               DECIMAL(12,4) NULL,
    pos_theta           DECIMAL(8,4) NULL,
    pos_updated_at      DATETIME(3)  NULL,
    last_node_id        VARCHAR(40)  NULL,
    last_heartbeat_at   DATETIME(3)  NULL,
    mqtt_topic_prefix   VARCHAR(128) NULL,
    created_at          DATETIME(3)  NOT NULL,
    updated_at          DATETIME(3)  NOT NULL,
    PRIMARY KEY (robot_id),
    UNIQUE KEY uk_robot_serial (serial_number),
    UNIQUE KEY uk_robot_fleet_name (fleet_name, robot_name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE tb_cart (
    cart_id            VARCHAR(40)  NOT NULL,
    cart_code          VARCHAR(64)  NULL,
    status             VARCHAR(16)  NOT NULL DEFAULT 'IDLE',
    location_status    VARCHAR(16)  NOT NULL DEFAULT 'UNKNOWN',
    current_node_id    VARCHAR(40)  NULL,
    current_order_id   VARCHAR(40)  NULL,
    gps_x              DECIMAL(12,4) NULL,
    gps_y              DECIMAL(12,4) NULL,
    gps_updated_at     DATETIME(3)  NULL,
    version            BIGINT       NOT NULL DEFAULT 0,
    created_at         DATETIME(3)  NOT NULL,
    updated_at         DATETIME(3)  NOT NULL,
    PRIMARY KEY (cart_id),
    UNIQUE KEY uk_cart_code (cart_code),
    KEY idx_cart_status (status, location_status),
    KEY idx_cart_current_order (current_order_id),
    CONSTRAINT fk_cart_node FOREIGN KEY (current_node_id) REFERENCES tb_node(node_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- =====================================================
-- Order tables
-- =====================================================

CREATE TABLE tb_order (
    order_id        VARCHAR(40)  NOT NULL,
    order_type      VARCHAR(32)  NOT NULL,
    order_status    VARCHAR(32)  NOT NULL,
    requester_type  VARCHAR(16)  NOT NULL DEFAULT 'SYSTEM',
    priority        INT          NULL,
    cart_id         VARCHAR(40)  NULL,
    pick_node_id    VARCHAR(40)  NULL,
    drop_node_id    VARCHAR(40)  NULL,
    robot_id        VARCHAR(40)  NULL,
    rmf_order_id    VARCHAR(128) NULL,
    metadata_json   JSON         NULL,
    version         BIGINT       NOT NULL DEFAULT 0,
    created_at      DATETIME(3)  NOT NULL,
    updated_at      DATETIME(3)  NOT NULL,
    dispatched_at   DATETIME(3)  NULL,
    started_at      DATETIME(3)  NULL,
    completed_at    DATETIME(3)  NULL,
    cancelled_at    DATETIME(3)  NULL,
    PRIMARY KEY (order_id),
    UNIQUE KEY uk_order_rmf_order_id (rmf_order_id),
    KEY idx_order_status (order_status),
    KEY idx_order_robot_status (robot_id, order_status),
    KEY idx_order_type_status (order_type, order_status),
    CONSTRAINT fk_order_cart FOREIGN KEY (cart_id) REFERENCES tb_cart(cart_id),
    CONSTRAINT fk_order_pick FOREIGN KEY (pick_node_id) REFERENCES tb_node(node_id),
    CONSTRAINT fk_order_drop FOREIGN KEY (drop_node_id) REFERENCES tb_node(node_id),
    CONSTRAINT fk_order_robot FOREIGN KEY (robot_id) REFERENCES tb_robot(robot_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE tb_order_type_template (
    template_id      VARCHAR(40)  NOT NULL,
    order_type       VARCHAR(32)  NOT NULL,
    definition_json  JSON         NOT NULL,
    version          INT          NOT NULL DEFAULT 1,
    created_at       DATETIME(3)  NOT NULL,
    updated_at       DATETIME(3)  NOT NULL,
    PRIMARY KEY (template_id),
    UNIQUE KEY uk_template_order_type (order_type)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE tb_order_task_exec (
    exec_id            VARCHAR(40)  NOT NULL,
    order_id           VARCHAR(40)  NOT NULL,
    template_task_id   VARCHAR(40)  NULL,
    task_seq           INT          NOT NULL,
    task_type          VARCHAR(16)  NOT NULL,
    phase_role         VARCHAR(32)  NOT NULL,
    node_role          VARCHAR(32)  NULL,
    resource_effect    VARCHAR(32)  NOT NULL DEFAULT 'NONE',
    node_id            VARCHAR(40)  NULL,
    cart_id            VARCHAR(40)  NULL,
    robot_id           VARCHAR(40)  NULL,
    params_json        JSON         NULL,
    task_status        VARCHAR(16)  NOT NULL DEFAULT 'PENDING',
    started_at         DATETIME(3)  NULL,
    completed_at       DATETIME(3)  NULL,
    detection_method   VARCHAR(32)  NULL,
    created_at         DATETIME(3)  NOT NULL,
    updated_at         DATETIME(3)  NOT NULL,
    PRIMARY KEY (exec_id),
    UNIQUE KEY uk_exec_order_seq (order_id, task_seq),
    KEY idx_exec_order_role (order_id, phase_role),
    KEY idx_exec_cart_status (cart_id, task_status),
    CONSTRAINT fk_exec_order FOREIGN KEY (order_id) REFERENCES tb_order(order_id),
    CONSTRAINT fk_exec_node FOREIGN KEY (node_id) REFERENCES tb_node(node_id),
    CONSTRAINT fk_exec_cart FOREIGN KEY (cart_id) REFERENCES tb_cart(cart_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE tb_order_rmf_phase_exec (
    phase_exec_id      VARCHAR(40)  NOT NULL,
    order_id           VARCHAR(40)  NOT NULL,
    exec_id            VARCHAR(40)  NULL,
    rmf_order_id       VARCHAR(128) NOT NULL,
    phase_seq          INT          NOT NULL,
    phase_role         VARCHAR(32)  NOT NULL,
    rmf_phase_id       INT          NULL,
    phase_category     VARCHAR(64)  NULL,
    rmf_phase_name     VARCHAR(128) NULL,
    rmf_phase_status   VARCHAR(16)  NOT NULL DEFAULT 'PENDING',
    final_event_id     INT          NULL,
    started_at         DATETIME(3)  NULL,
    completed_at       DATETIME(3)  NULL,
    last_seen_at       DATETIME(3)  NOT NULL,
    raw_phase          JSON         NULL,
    created_at         DATETIME(3)  NOT NULL,
    updated_at         DATETIME(3)  NOT NULL,
    PRIMARY KEY (phase_exec_id),
    UNIQUE KEY uk_phase_rmf_phase (rmf_order_id, rmf_phase_id),
    KEY idx_phase_order_seq (order_id, phase_seq),
    KEY idx_phase_exec (exec_id),
    CONSTRAINT fk_phase_order FOREIGN KEY (order_id) REFERENCES tb_order(order_id),
    CONSTRAINT fk_phase_exec FOREIGN KEY (exec_id) REFERENCES tb_order_task_exec(exec_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- =====================================================
-- RMF task mirror (BACKEND + RMF_NATIVE + UNKNOWN)
-- =====================================================

CREATE TABLE tb_rmf_task_mirror (
    rmf_task_id              VARCHAR(128) NOT NULL,
    source_type              VARCHAR(16)  NOT NULL DEFAULT 'UNKNOWN',
    linked_order_id          VARCHAR(40)  NULL,
    requester                VARCHAR(64)  NULL,
    labels_json              JSON         NULL,
    marker_backend_order_id  VARCHAR(40)  NULL,
    marker_source            VARCHAR(32)  NULL,
    rmf_category             VARCHAR(64)  NULL,
    rmf_status               VARCHAR(32)  NULL,
    dispatch_status          VARCHAR(32)  NULL,
    assigned_fleet           VARCHAR(64)  NULL,
    assigned_robot_id        VARCHAR(64)  NULL,
    phase_summary_json       JSON         NULL,
    raw_task_json            JSON         NULL,
    start_at                 DATETIME(3)  NULL,
    finish_at                DATETIME(3)  NULL,
    terminal_at              DATETIME(3)  NULL,
    first_seen_at            DATETIME(3)  NOT NULL,
    last_seen_at             DATETIME(3)  NOT NULL,
    created_at               DATETIME(3)  NOT NULL,
    updated_at               DATETIME(3)  NOT NULL,
    PRIMARY KEY (rmf_task_id),
    KEY idx_mirror_source_status (source_type, rmf_status),
    KEY idx_mirror_linked_order (linked_order_id),
    KEY idx_mirror_robot_status (assigned_robot_id, rmf_status)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- =====================================================
-- Node reservation (ACTIVE-only UNIQUE via generated column)
-- =====================================================

CREATE TABLE tb_node_reservation (
    reservation_id    VARCHAR(40)  NOT NULL,
    node_id           VARCHAR(40)  NOT NULL,
    reservation_type  VARCHAR(16)  NOT NULL,
    order_id          VARCHAR(40)  NOT NULL,
    cart_id           VARCHAR(40)  NULL,
    status            VARCHAR(16)  NOT NULL DEFAULT 'ACTIVE',
    reserved_at       DATETIME(3)  NOT NULL,
    released_at       DATETIME(3)  NULL,
    created_at        DATETIME(3)  NOT NULL,
    updated_at        DATETIME(3)  NOT NULL,
    active_key        VARCHAR(80)  GENERATED ALWAYS AS (
        CASE WHEN status = 'ACTIVE'
             THEN CONCAT(node_id, ':', reservation_type)
             ELSE NULL END
    ) VIRTUAL,
    PRIMARY KEY (reservation_id),
    UNIQUE KEY uk_reservation_active (active_key),
    KEY idx_reservation_order_status (order_id, status),
    KEY idx_reservation_node_status (node_id, status),
    CONSTRAINT fk_reservation_order FOREIGN KEY (order_id) REFERENCES tb_order(order_id),
    CONSTRAINT fk_reservation_node FOREIGN KEY (node_id) REFERENCES tb_node(node_id)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- =====================================================
-- Logs (append-only)
-- =====================================================

CREATE TABLE tb_order_status_log (
    log_id        BIGINT       NOT NULL AUTO_INCREMENT,
    order_id      VARCHAR(40)  NOT NULL,
    prev_status   VARCHAR(32)  NULL,
    new_status    VARCHAR(32)  NOT NULL,
    changed_by    VARCHAR(64)  NOT NULL DEFAULT 'SYSTEM',
    reason        TEXT         NULL,
    payload_json  JSON         NULL,
    created_at    DATETIME(3)  NOT NULL,
    PRIMARY KEY (log_id),
    KEY idx_status_log_order (order_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE tb_task_exec_log (
    log_id          BIGINT       NOT NULL AUTO_INCREMENT,
    exec_id         VARCHAR(40)  NOT NULL,
    order_id        VARCHAR(40)  NOT NULL,
    prev_status     VARCHAR(16)  NULL,
    new_status      VARCHAR(16)  NOT NULL,
    phase_exec_id   VARCHAR(40)  NULL,
    detection_method VARCHAR(32) NULL,
    changed_by      VARCHAR(64)  NOT NULL DEFAULT 'SYSTEM',
    reason          TEXT         NULL,
    payload_json    JSON         NULL,
    created_at      DATETIME(3)  NOT NULL,
    PRIMARY KEY (log_id),
    KEY idx_exec_log_order (order_id, created_at),
    KEY idx_exec_log_exec (exec_id, created_at)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

-- =====================================================
-- Order type template seed (CART_DELIVERY / CART_RETURN)
-- =====================================================

INSERT INTO tb_order_type_template (template_id, order_type, definition_json, version, created_at, updated_at)
VALUES
(
    'TPL_CART_DELIVERY',
    'CART_DELIVERY',
    JSON_ARRAY(
        JSON_OBJECT('task_seq', 1, 'task_type', 'MOVE', 'phase_role', 'GO_TO_PICK', 'node_role', 'PICK_NODE', 'resource_effect', 'NONE'),
        JSON_OBJECT('task_seq', 2, 'task_type', 'PICK', 'phase_role', 'PICK_ACTION', 'node_role', 'PICK_NODE', 'resource_effect', 'PICK_COMPLETE'),
        JSON_OBJECT('task_seq', 3, 'task_type', 'MOVE', 'phase_role', 'GO_TO_DROP', 'node_role', 'DROP_NODE', 'resource_effect', 'NONE'),
        JSON_OBJECT('task_seq', 4, 'task_type', 'DROP', 'phase_role', 'DROP_ACTION', 'node_role', 'DROP_NODE', 'resource_effect', 'DELIVERY_COMPLETE')
    ),
    1,
    NOW(3),
    NOW(3)
),
(
    'TPL_CART_RETURN',
    'CART_RETURN',
    JSON_ARRAY(
        JSON_OBJECT('task_seq', 1, 'task_type', 'MOVE', 'phase_role', 'GO_TO_PICK', 'node_role', 'PICK_NODE', 'resource_effect', 'NONE'),
        JSON_OBJECT('task_seq', 2, 'task_type', 'PICK', 'phase_role', 'PICK_ACTION', 'node_role', 'PICK_NODE', 'resource_effect', 'PICK_COMPLETE'),
        JSON_OBJECT('task_seq', 3, 'task_type', 'MOVE', 'phase_role', 'GO_TO_DROP', 'node_role', 'DROP_NODE', 'resource_effect', 'NONE'),
        JSON_OBJECT('task_seq', 4, 'task_type', 'DROP', 'phase_role', 'DROP_ACTION', 'node_role', 'DROP_NODE', 'resource_effect', 'RETURN_COMPLETE')
    ),
    1,
    NOW(3),
    NOW(3)
);
