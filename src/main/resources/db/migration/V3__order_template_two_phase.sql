-- refactor: PICK/DROP 2-phase compose (perform_action 2 개) 로 전환.
-- MOVE row 제거. fleet adapter 가 perform_action 안에서 이동까지 처리.

DELETE FROM tb_order_type_template
 WHERE order_type IN ('CART_DELIVERY', 'CART_RETURN');

INSERT INTO tb_order_type_template
    (template_task_id, order_type, task_seq, task_type, default_params, created_at, updated_at)
VALUES
    ('T-CD-PICK', 'CART_DELIVERY', 1, 'PICK', NULL, NOW(3), NOW(3)),
    ('T-CD-DROP', 'CART_DELIVERY', 2, 'DROP', NULL, NOW(3), NOW(3)),
    ('T-CR-PICK', 'CART_RETURN',   1, 'PICK', NULL, NOW(3), NOW(3)),
    ('T-CR-DROP', 'CART_RETURN',   2, 'DROP', NULL, NOW(3), NOW(3));
