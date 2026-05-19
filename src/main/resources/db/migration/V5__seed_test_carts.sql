-- Seed test carts for CART_DELIVERY / CART_RETURN scenarios.
-- IDLE 카트는 즉시 CART_DELIVERY Order 생성 가능, IN_USE 카트는 CART_RETURN 가능.
-- cart.current_node_id 는 graph 의 PICKDROP 노드(V4 시드) 와 매칭되어야 한다.

INSERT INTO tb_cart
    (cart_id, cart_code, status, location_status, current_node_id, current_order_id,
     gps_x, gps_y, gps_updated_at, created_at, updated_at)
VALUES
    -- IDLE: CART_DELIVERY 테스트용
    ('C-001', 'CART-001', 'IDLE',   'NODE_MAPPED', 'goal_A',  NULL, NULL, NULL, NULL, NOW(3), NOW(3)),
    ('C-002', 'CART-002', 'IDLE',   'NODE_MAPPED', 'goal_B',  NULL, NULL, NULL, NULL, NOW(3), NOW(3)),
    ('C-003', 'CART-003', 'IDLE',   'NODE_MAPPED', 'start_A', NULL, NULL, NULL, NULL, NOW(3), NOW(3)),

    -- IN_USE: CART_RETURN 테스트용
    ('C-004', 'CART-004', 'IN_USE', 'NODE_MAPPED', 'goal_C',  NULL, NULL, NULL, NULL, NOW(3), NOW(3)),
    ('C-005', 'CART-005', 'IN_USE', 'NODE_MAPPED', 'goal_D',  NULL, NULL, NULL, NULL, NOW(3), NOW(3));
