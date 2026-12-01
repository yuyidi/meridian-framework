ALTER TABLE sys_role
  ADD COLUMN data_scope TINYINT NOT NULL DEFAULT 4
  AFTER status;

UPDATE sys_role SET data_scope = 1 WHERE code IN ('SUPER_ADMIN', 'SYSTEM_ADMIN') AND deleted = 0;
UPDATE sys_role SET data_scope = 4 WHERE code = 'USER' AND deleted = 0;
