INSERT INTO sys_menu(id, parent_id, name, type, route_path, component_key, permission, icon, sort, visible, status)
VALUES (114, 101, '重置用户密码', 3, NULL, NULL, 'system:user:reset-password', NULL, 114, 1, 1);

INSERT IGNORE INTO sys_role_menu(id, role_id, menu_id) VALUES (2023, 3, 114);
INSERT IGNORE INTO sys_role_menu(id, role_id, menu_id) VALUES (1114, 1, 114);
