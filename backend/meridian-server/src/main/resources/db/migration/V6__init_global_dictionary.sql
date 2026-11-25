CREATE TABLE sys_dict_type (
  id BIGINT NOT NULL PRIMARY KEY,
  code VARCHAR(64) NOT NULL,
  name VARCHAR(64) NOT NULL,
  status TINYINT NOT NULL DEFAULT 1,
  remark VARCHAR(255) NULL,
  created_by BIGINT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_by BIGINT NULL,
  updated_at DATETIME NULL,
  deleted TINYINT NOT NULL DEFAULT 0,
  delete_token BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT uk_sys_dict_type_code UNIQUE(code, delete_token),
  INDEX idx_sys_dict_type_name(name)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE sys_dict_item (
  id BIGINT NOT NULL PRIMARY KEY,
  type_id BIGINT NOT NULL,
  label VARCHAR(64) NOT NULL,
  value VARCHAR(64) NOT NULL,
  sort INT NOT NULL DEFAULT 0,
  status TINYINT NOT NULL DEFAULT 1,
  remark VARCHAR(255) NULL,
  created_by BIGINT NULL,
  created_at DATETIME NOT NULL DEFAULT CURRENT_TIMESTAMP,
  updated_by BIGINT NULL,
  updated_at DATETIME NULL,
  deleted TINYINT NOT NULL DEFAULT 0,
  delete_token BIGINT NOT NULL DEFAULT 0,
  CONSTRAINT uk_sys_dict_item_type_value UNIQUE(type_id, value, delete_token),
  CONSTRAINT fk_sys_dict_item_type FOREIGN KEY(type_id) REFERENCES sys_dict_type(id),
  INDEX idx_sys_dict_item_type_sort(type_id, sort)
) ENGINE=InnoDB DEFAULT CHARSET=utf8mb4 COLLATE=utf8mb4_0900_ai_ci;

INSERT INTO sys_menu(id, parent_id, name, type, route_path, component_key, permission, icon, sort, visible, status)
VALUES (118, 100, '字典管理', 2, '/system/dicts', 'system/dicts/index', 'system:dict:list', NULL, 118, 1, 1);

INSERT INTO sys_menu(id, parent_id, name, type, route_path, component_key, permission, icon, sort, visible, status)
VALUES
  (151, 118, '创建字典类型', 3, NULL, NULL, 'system:dict:create', NULL, 151, 1, 1),
  (152, 118, '更新字典类型', 3, NULL, NULL, 'system:dict:update', NULL, 152, 1, 1),
  (153, 118, '删除字典类型', 3, NULL, NULL, 'system:dict:delete', NULL, 153, 1, 1),
  (154, 118, '查看字典项', 3, NULL, NULL, 'system:dict-item:list', NULL, 154, 1, 1),
  (155, 118, '创建字典项', 3, NULL, NULL, 'system:dict-item:create', NULL, 155, 1, 1),
  (156, 118, '更新字典项', 3, NULL, NULL, 'system:dict-item:update', NULL, 156, 1, 1),
  (157, 118, '删除字典项', 3, NULL, NULL, 'system:dict-item:delete', NULL, 157, 1, 1);

INSERT INTO sys_role_menu(id, role_id, menu_id)
VALUES
  (1118, 1, 118),
  (1151, 1, 151),
  (1152, 1, 152),
  (1153, 1, 153),
  (1154, 1, 154),
  (1155, 1, 155),
  (1156, 1, 156),
  (1157, 1, 157);

INSERT INTO sys_role_menu(id, role_id, menu_id)
VALUES
  (2118, 3, 118),
  (2151, 3, 151),
  (2152, 3, 152),
  (2153, 3, 153),
  (2154, 3, 154),
  (2155, 3, 155),
  (2156, 3, 156),
  (2157, 3, 157);
