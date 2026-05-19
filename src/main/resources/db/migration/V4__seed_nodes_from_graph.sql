-- Seed tb_node from docs/graph.yaml (building_name=battle_royale, level=L1)
--   - vertices with non-empty `name`  → node_id = name, node_type = 'PICKDROP'
--   - vertices with empty name        → node_id = N-AUTO-NN, node_type = 'NORMAL'
-- 21 vertices total: 8 PICKDROP + 13 NORMAL.

INSERT INTO tb_node
    (node_id, map_id, node_name, node_type, node_state, pos_x, pos_y, enabled, created_at, updated_at)
VALUES
    -- PICKDROP (graph vertex name 그대로 사용)
    ('start_A', 'battle_royale_L1', 'start_A', 'PICKDROP', 'USABLE',  5.6762,  -2.0429, 1, NOW(3), NOW(3)),
    ('start_B', 'battle_royale_L1', 'start_B', 'PICKDROP', 'USABLE',  2.0382,  -5.6757, 1, NOW(3), NOW(3)),
    ('start_C', 'battle_royale_L1', 'start_C', 'PICKDROP', 'USABLE', 16.9660,  -2.0331, 1, NOW(3), NOW(3)),
    ('start_D', 'battle_royale_L1', 'start_D', 'PICKDROP', 'USABLE',  2.0288, -16.9795, 1, NOW(3), NOW(3)),
    ('goal_A',  'battle_royale_L1', 'goal_A',  'PICKDROP', 'USABLE', 16.9598, -20.6125, 1, NOW(3), NOW(3)),
    ('goal_B',  'battle_royale_L1', 'goal_B',  'PICKDROP', 'USABLE', 20.6083, -16.9788, 1, NOW(3), NOW(3)),
    ('goal_C',  'battle_royale_L1', 'goal_C',  'PICKDROP', 'USABLE',  5.6792, -20.6129, 1, NOW(3), NOW(3)),
    ('goal_D',  'battle_royale_L1', 'goal_D',  'PICKDROP', 'USABLE', 20.6153,  -5.6811, 1, NOW(3), NOW(3)),

    -- NORMAL (graph 의 무명 vertex; 좌표 순으로 N-AUTO-NN 부여)
    ('N-AUTO-01', 'battle_royale_L1', NULL, 'NORMAL', 'USABLE',  5.6762,  -5.6757, 1, NOW(3), NOW(3)),
    ('N-AUTO-02', 'battle_royale_L1', NULL, 'NORMAL', 'USABLE', 16.9672, -16.9714, 1, NOW(3), NOW(3)),
    ('N-AUTO-03', 'battle_royale_L1', NULL, 'NORMAL', 'USABLE', 16.9660,  -5.6796, 1, NOW(3), NOW(3)),
    ('N-AUTO-04', 'battle_royale_L1', NULL, 'NORMAL', 'USABLE',  5.6792, -16.9710, 1, NOW(3), NOW(3)),
    ('N-AUTO-05', 'battle_royale_L1', NULL, 'NORMAL', 'USABLE', 15.5404,  -7.1307, 1, NOW(3), NOW(3)),
    ('N-AUTO-06', 'battle_royale_L1', NULL, 'NORMAL', 'USABLE', 13.0531,  -9.5958, 1, NOW(3), NOW(3)),
    ('N-AUTO-07', 'battle_royale_L1', NULL, 'NORMAL', 'USABLE', 15.5393, -15.5390, 1, NOW(3), NOW(3)),
    ('N-AUTO-08', 'battle_royale_L1', NULL, 'NORMAL', 'USABLE', 13.0340, -13.0445, 1, NOW(3), NOW(3)),
    ('N-AUTO-09', 'battle_royale_L1', NULL, 'NORMAL', 'USABLE',  7.1313, -15.5397, 1, NOW(3), NOW(3)),
    ('N-AUTO-10', 'battle_royale_L1', NULL, 'NORMAL', 'USABLE',  9.5898, -13.0712, 1, NOW(3), NOW(3)),
    ('N-AUTO-11', 'battle_royale_L1', NULL, 'NORMAL', 'USABLE',  7.1338,  -7.1326, 1, NOW(3), NOW(3)),
    ('N-AUTO-12', 'battle_royale_L1', NULL, 'NORMAL', 'USABLE',  9.5898,  -9.5923, 1, NOW(3), NOW(3)),
    ('N-AUTO-13', 'battle_royale_L1', NULL, 'NORMAL', 'USABLE', 11.3242, -11.3307, 1, NOW(3), NOW(3));
