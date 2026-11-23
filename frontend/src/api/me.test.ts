import { beforeEach, describe, expect, it, vi } from 'vitest';
import { loadMenus, loadPermissions, loadProfile } from './me';
import { http } from './http';
import type { MenuNode, ProfileResponse } from './types';

vi.mock('./http', () => ({ http: { get: vi.fn() } }));

const profile: ProfileResponse = {
  id: '1',
  username: 'admin',
  nickname: 'Administrator',
  roles: ['ADMIN'],
};

const menus: MenuNode[] = [{
  id: 'menu-workbench',
  parentId: null,
  name: 'Workbench',
  type: 1,
  routePath: '/',
  componentKey: 'WorkbenchPage',
  permission: null,
  icon: null,
  sort: 0,
  visible: true,
  children: [],
}];

describe('current user api', () => {
  beforeEach(() => {
    vi.mocked(http.get).mockReset();
  });

  it('loads and unwraps the required profile', async () => {
    vi.mocked(http.get).mockResolvedValue({
      data: { code: 0, message: 'success', data: profile },
    });

    await expect(loadProfile()).resolves.toEqual(profile);
    expect(http.get).toHaveBeenCalledWith('/me/profile');
  });

  it('loads and unwraps required menus', async () => {
    vi.mocked(http.get).mockResolvedValue({
      data: { code: 0, message: 'success', data: menus },
    });

    await expect(loadMenus()).resolves.toEqual(menus);
    expect(http.get).toHaveBeenCalledWith('/me/menus');
  });

  it('loads and unwraps required permissions', async () => {
    vi.mocked(http.get).mockResolvedValue({
      data: { code: 0, message: 'success', data: ['profile:self:view'] },
    });

    await expect(loadPermissions()).resolves.toEqual(['profile:self:view']);
    expect(http.get).toHaveBeenCalledWith('/me/permissions');
  });

  it('rejects a successful profile result without data', async () => {
    vi.mocked(http.get).mockResolvedValue({
      data: { code: 0, message: 'profile missing', data: null },
    });

    await expect(loadProfile()).rejects.toThrow('profile missing');
  });
});
