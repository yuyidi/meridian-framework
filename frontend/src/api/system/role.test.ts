import { beforeEach, describe, expect, expectTypeOf, it, vi } from 'vitest';
import {
  ROLE_DATA_SCOPES,
  assignRoleMenus,
  createRole,
  deleteRole,
  getRoleMenus,
  loadRoles,
  updateRole,
} from './role';
import { http } from '../http';
import type {
  RoleCreateRequest,
  RoleDataScope,
  RoleDetailResponse,
  RoleSummaryResponse,
  RoleUpdateRequest,
} from './types';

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
  dataScope: 'ORG_ONLY',
};

const role: RoleDetailResponse = {
  ...summary,
  description: 'Basic signed-in user',
  createdAt: '2026-11-23T00:00:00',
  dataScope: 'SELF',
};

describe('role api', () => {
  beforeEach(() => {
    vi.mocked(http.get).mockReset();
    vi.mocked(http.post).mockReset();
    vi.mocked(http.put).mockReset();
    vi.mocked(http.delete).mockReset();
  });

  it('defines exactly the supported role data scopes', () => {
    expect([...ROLE_DATA_SCOPES]).toEqual([
      'ALL',
      'ORG_AND_CHILDREN',
      'ORG_ONLY',
      'SELF',
    ]);
  });

  it('requires dataScope on role responses and keeps requests optional', () => {
    expectTypeOf<RoleSummaryResponse['dataScope']>().toEqualTypeOf<RoleDataScope>();
    expectTypeOf<RoleDetailResponse['dataScope']>().toEqualTypeOf<RoleDataScope>();
    expectTypeOf<RoleCreateRequest['dataScope']>().toEqualTypeOf<RoleDataScope | undefined>();
    expectTypeOf<RoleUpdateRequest['dataScope']>().toEqualTypeOf<RoleDataScope | undefined>();
  });

  it('loads and unwraps roles', async () => {
    vi.mocked(http.get).mockResolvedValue({
      data: { code: 0, message: 'success', data: [summary] },
    });

    const roles = await loadRoles();

    expect(roles).toEqual([summary]);
    expect(roles[0]?.dataScope).toBe('ORG_ONLY');
    expect(http.get).toHaveBeenCalledWith('/system/roles');
  });

  it('creates a role', async () => {
    const request: RoleCreateRequest = {
      name: '运营',
      code: 'OPERATOR',
      description: 'Operations user',
      status: 1,
      dataScope: 'ALL',
    };
    vi.mocked(http.post).mockResolvedValue({
      data: { code: 0, message: 'success', data: { ...role, dataScope: 'ALL' } },
    });

    const createdRole = await createRole(request);

    expect(createdRole).toMatchObject({ dataScope: 'ALL' });
    expect(http.post).toHaveBeenCalledWith('/system/roles', request);
    expect(http.post).toHaveBeenLastCalledWith(
      '/system/roles',
      expect.objectContaining({ dataScope: 'ALL' }),
    );
  });

  it('updates a role without changing code', async () => {
    const request: RoleUpdateRequest = {
      name: '普通用户',
      description: null,
      status: 1,
      dataScope: 'ORG_AND_CHILDREN',
    };
    vi.mocked(http.put).mockResolvedValue({
      data: {
        code: 0,
        message: 'success',
        data: { ...role, description: null, dataScope: 'ORG_AND_CHILDREN' },
      },
    });

    const updatedRole = await updateRole('2', request);

    expect(updatedRole).toMatchObject({
      description: null,
      dataScope: 'ORG_AND_CHILDREN',
    });
    expect(http.put).toHaveBeenCalledWith('/system/roles/2', request);
    expect(http.put).toHaveBeenLastCalledWith(
      '/system/roles/2',
      expect.objectContaining({ dataScope: 'ORG_AND_CHILDREN' }),
    );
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
