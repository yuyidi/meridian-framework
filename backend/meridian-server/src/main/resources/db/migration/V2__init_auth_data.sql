INSERT INTO sys_org(id, parent_id, name, path, sort, status, remark)
VALUES (1, NULL, 'Meridian', '/1/', 1, 1, 'Default root organization');

INSERT INTO sys_role(id, name, code, description, status)
VALUES
  (1, '超级管理员', 'SUPER_ADMIN', 'Built-in super administrator', 1),
  (2, '普通用户', 'USER', 'Basic signed-in user', 1);

INSERT INTO sys_menu(id, parent_id, name, type, route_path, component_key, permission, icon, sort, visible, status)
VALUES
  (1, NULL, '工作台', 2, '/', 'dashboard/workbench', NULL, NULL, 1, 1, 1),
  (2, NULL, '个人中心', 2, '/profile', 'profile/index', NULL, NULL, 2, 1, 1),
  (3, 2, '查看个人中心', 3, NULL, NULL, 'profile:view', NULL, 1, 1, 1);

INSERT INTO sys_role_menu(id, role_id, menu_id)
VALUES
  (1, 1, 1), (2, 1, 2), (3, 1, 3),
  (4, 2, 1), (5, 2, 2), (6, 2, 3);

INSERT INTO sys_config(id, config_key, config_name, config_value, value_type, description)
VALUES
  (1, 'site.name', '站点名称', 'Meridian Framework', 'string', 'Default site name'),
  (2, 'system.default-home', '默认首页', '/', 'string', 'Default workbench route');
