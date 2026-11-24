import { beforeEach, describe, expect, it, vi } from 'vitest';
import {
  assignRoleMenus,
  createRole,
  deleteRole,
  getRoleMenus,
  loadRoles,
  updateRole,
} from './role';
import { http } from '../http';
import type { RoleDetailResponse, RoleSummaryResponse } from './types';

vi.mock('../http', () => ({
  http: {
    get: vi.fn(),
    post: vi.fn(),
    put: vi.fn(),
    delete: vi.fn(),
  },
}));

const summary: RoleSummaryResponse = {
  id: '2',
  name: '普通用户',
  code: 'USER',
  status: 1,
};

const role: RoleDetailResponse = {
  ...summary,
  description: 'Basic signed-in user',
  createdAt: '2026-11-23T00:00:00',
};

describe('role api', () => {
  beforeEach(() => {
    vi.mocked(http.get).mockReset();
    vi.mocked(http.post).mockReset();
    vi.mocked(http.put).mockReset();
    vi.mocked(http.delete).mockReset();
  });

  it('loads and unwraps roles', async () => {
    vi.mocked(http.get).mockResolvedValue({
      data: { code: 0, message: 'success', data: [summary] },
    });

    await expect(loadRoles()).resolves.toEqual([summary]);
    expect(http.get).toHaveBeenCalledWith('/system/roles');
  });

  it('creates a role', async () => {
    const request = {
      name: '运营',
      code: 'OPERATOR',
      description: 'Operations user',
      status: 1,
    };
    vi.mocked(http.post).mockResolvedValue({
      data: { code: 0, message: 'success', data: role },
    });

    await expect(createRole(request)).resolves.toEqual(role);
    expect(http.post).toHaveBeenCalledWith('/system/roles', request);
  });

  it('updates a role without changing code', async () => {
    const request = { name: '普通用户', description: null, status: 1 };
    vi.mocked(http.put).mockResolvedValue({
      data: { code: 0, message: 'success', data: { ...role, description: null } },
    });

    await expect(updateRole('2', request)).resolves.toMatchObject({ description: null });
    expect(http.put).toHaveBeenCalledWith('/system/roles/2', request);
  });

  it('deletes a role', async () => {
    vi.mocked(http.delete).mockResolvedValue({
      data: { code: 0, message: 'success', data: null },
    });

    await expect(deleteRole('2')).resolves.toBeUndefined();
    expect(http.delete).toHaveBeenCalledWith('/system/roles/2');
  });

  it('gets and assigns role menus', async () => {
    vi.mocked(http.get).mockResolvedValue({
      data: { code: 0, message: 'success', data: { roleId: '2', menuIds: ['1', '2'] } },
    });
    await expect(getRoleMenus('2')).resolves.toEqual({ roleId: '2', menuIds: ['1', '2'] });
    expect(http.get).toHaveBeenCalledWith('/system/roles/2/menus');

    vi.mocked(http.put).mockResolvedValue({
      data: { code: 0, message: 'success', data: null },
    });
    await expect(assignRoleMenus('2', ['1', '2', '100'])).resolves.toBeUndefined();
    expect(http.put).toHaveBeenCalledWith('/system/roles/2/menus', { menuIds: ['1', '2', '100'] });
  });
});
