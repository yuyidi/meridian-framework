UPDATE sys_menu
SET component_key = 'dashboard/workbench'
WHERE id = 1 AND component_key IS NULL;

UPDATE sys_menu
SET component_key = 'profile/index'
WHERE id = 2 AND component_key IS NULL;

UPDATE sys_menu
SET permission = 'profile:self:view'
WHERE id = 3 AND permission = 'profile:view';

INSERT INTO sys_menu(id, parent_id, name, type, route_path, component_key, permission, icon, sort, visible, status)
VALUES (4, 2, '更新个人资料', 3, NULL, NULL, 'profile:self:update', NULL, 2, 1, 1);

INSERT INTO sys_menu(id, parent_id, name, type, route_path, component_key, permission, icon, sort, visible, status)
VALUES (100, NULL, '系统管理', 1, '/system', NULL, NULL, NULL, 100, 1, 1);

INSERT INTO sys_menu(id, parent_id, name, type, route_path, component_key, permission, icon, sort, visible, status)
VALUES
  (101, 100, '用户管理', 2, '/system/users', 'system/users/index', 'system:user:list', NULL, 101, 1, 1),
  (102, 100, '角色管理', 2, '/system/roles', 'system/roles/index', 'system:role:list', NULL, 102, 1, 1),
  (103, 100, '菜单管理', 2, '/system/menus', 'system/menus/index', 'system:menu:list', NULL, 103, 1, 1),
  (104, 100, '组织管理', 2, '/system/orgs', 'system/orgs/index', 'system:org:list', NULL, 104, 1, 1);

INSERT INTO sys_menu(id, parent_id, name, type, route_path, component_key, permission, icon, sort, visible, status)
VALUES
  (110, 101, '创建用户', 3, NULL, NULL, 'system:user:create', NULL, 110, 1, 1),
  (111, 101, '更新用户', 3, NULL, NULL, 'system:user:update', NULL, 111, 1, 1),
  (112, 101, '删除用户', 3, NULL, NULL, 'system:user:delete', NULL, 112, 1, 1),
  (113, 101, '分配用户角色', 3, NULL, NULL, 'system:user:assign-role', NULL, 113, 1, 1),
  (120, 102, '创建角色', 3, NULL, NULL, 'system:role:create', NULL, 120, 1, 1),
  (121, 102, '更新角色', 3, NULL, NULL, 'system:role:update', NULL, 121, 1, 1),
  (122, 102, '删除角色', 3, NULL, NULL, 'system:role:delete', NULL, 122, 1, 1),
  (123, 102, '分配角色菜单', 3, NULL, NULL, 'system:role:assign-menu', NULL, 123, 1, 1),
  (130, 103, '创建菜单', 3, NULL, NULL, 'system:menu:create', NULL, 130, 1, 1),
  (131, 103, '更新菜单', 3, NULL, NULL, 'system:menu:update', NULL, 131, 1, 1),
  (132, 103, '删除菜单', 3, NULL, NULL, 'system:menu:delete', NULL, 132, 1, 1),
  (140, 104, '创建组织', 3, NULL, NULL, 'system:org:create', NULL, 140, 1, 1),
  (141, 104, '更新组织', 3, NULL, NULL, 'system:org:update', NULL, 141, 1, 1),
  (142, 104, '删除组织', 3, NULL, NULL, 'system:org:delete', NULL, 142, 1, 1);

INSERT INTO sys_role(id, name, code, description, status)
VALUES (3, '系统管理员', 'SYSTEM_ADMIN', 'System administration role', 1);

INSERT IGNORE INTO sys_role_menu(id, role_id, menu_id)
SELECT 1000 + menu.id, 1, menu.id
FROM sys_menu menu
WHERE menu.deleted = 0;

INSERT INTO sys_role_menu(id, role_id, menu_id)
VALUES
  (2000, 3, 1), (2001, 3, 2), (2002, 3, 3), (2003, 3, 4),
  (2004, 3, 100), (2005, 3, 101), (2006, 3, 102),
  (2007, 3, 103), (2008, 3, 104),
  (2009, 3, 110), (2010, 3, 111), (2011, 3, 112),
  (2012, 3, 113), (2013, 3, 120), (2014, 3, 121),
  (2015, 3, 122), (2016, 3, 123), (2017, 3, 130),
  (2018, 3, 131), (2019, 3, 132), (2020, 3, 140),
  (2021, 3, 141), (2022, 3, 142);
