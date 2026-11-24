INSERT INTO sys_menu(id, parent_id, name, type, route_path, component_key, permission, icon, sort, visible, status)
VALUES
  (115, 100, '系统配置', 2, '/system/configs', 'system/configs/index', 'system:config:list', NULL, 115, 1, 1),
  (116, 100, '登录日志', 2, '/system/login-logs', 'system/login-logs/index', 'system:login-log:list', NULL, 116, 1, 1),
  (117, 100, '操作日志', 2, '/system/operation-logs', 'system/operation-logs/index', 'system:operation-log:list', NULL, 117, 1, 1);

INSERT INTO sys_menu(id, parent_id, name, type, route_path, component_key, permission, icon, sort, visible, status)
VALUES
  (150, 115, '更新系统配置', 3, NULL, NULL, 'system:config:update', NULL, 150, 1, 1);

INSERT INTO sys_menu(id, parent_id, name, type, route_path, component_key, permission, icon, sort, visible, status)
VALUES (5, 2, '修改密码', 3, NULL, NULL, 'profile:self:change-password', NULL, 5, 1, 1);

INSERT IGNORE INTO sys_role_menu(id, role_id, menu_id)
SELECT 2000 + menu.id, 1, menu.id
FROM sys_menu menu
WHERE menu.id IN (5, 115, 116, 117, 150);

INSERT IGNORE INTO sys_role_menu(id, role_id, menu_id)
VALUES
  (2100, 3, 115), (2101, 3, 116), (2102, 3, 117), (2103, 3, 150);
