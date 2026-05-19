-- refactor-design.md: tb_order_type_template 을 row-per-task 구조로 변경
-- 기존 row 는 2건 (CART_DELIVERY/CART_RETURN 의 definition_json) → 새 스키마에 맞게 재적재

DROP TABLE tb_order_type_template;

CREATE TABLE tb_order_type_template (
    template_task_id  VARCHAR(40) NOT NULL,
    order_type        VARCHAR(32) NOT NULL,
    task_seq          INT         NOT NULL,
    task_type         VARCHAR(16) NOT NULL,
    default_params    JSON        NULL,
    created_at        DATETIME(3) NOT NULL,
    updated_at        DATETIME(3) NOT NULL,
    PRIMARY KEY (template_task_id),
    UNIQUE KEY uk_template_order_seq (order_type, task_seq)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO tb_order_type_template
    (template_task_id, order_type, task_seq, task_type, default_params, created_at, updated_at)
VALUES
    ('T-CD-001', 'CART_DELIVERY', 1, 'MOVE', NULL, NOW(3), NOW(3)),
    ('T-CD-002', 'CART_DELIVERY', 2, 'PICK', NULL, NOW(3), NOW(3)),
    ('T-CD-003', 'CART_DELIVERY', 3, 'MOVE', NULL, NOW(3), NOW(3)),
    ('T-CD-004', 'CART_DELIVERY', 4, 'DROP', NULL, NOW(3), NOW(3)),
    ('T-CR-001', 'CART_RETURN',   1, 'MOVE', NULL, NOW(3), NOW(3)),
    ('T-CR-002', 'CART_RETURN',   2, 'PICK', NULL, NOW(3), NOW(3)),
    ('T-CR-003', 'CART_RETURN',   3, 'MOVE', NULL, NOW(3), NOW(3)),
    ('T-CR-004', 'CART_RETURN',   4, 'DROP', NULL, NOW(3), NOW(3));
