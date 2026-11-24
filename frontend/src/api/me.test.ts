import { beforeEach, describe, expect, it, vi } from 'vitest';
import { changePassword, loadMenus, loadPermissions, loadProfile, updateProfile } from './me';
import { http } from './http';
import type { MenuNode, PasswordChangeRequest, ProfileResponse, ProfileUpdateRequest } from './types';

vi.mock('./http', () => ({
  http: {
    get: vi.fn(),
    put: vi.fn(),
    patch: vi.fn(),
  },
}));

const profile: ProfileResponse = {
  id: '1',
  username: 'admin',
  nickname: 'Administrator',
  email: 'admin@example.com',
  phone: '13800000000',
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
    vi.mocked(http.put).mockReset();
    vi.mocked(http.patch).mockReset();
  });

  it('loads and unwraps the required profile', async () => {
    vi.mocked(http.get).mockResolvedValue({
      data: { code: 0, message: 'success', data: profile },
    });

    await expect(loadProfile()).resolves.toEqual(profile);
    expect(http.get).toHaveBeenCalledWith('/me/profile');
  });

  it('updates the current profile and unwraps the response', async () => {
    const request: ProfileUpdateRequest = {
      nickname: 'Integration Administrator',
      email: 'integration-admin@example.com',
      phone: '13900000000',
    };
    vi.mocked(http.put).mockResolvedValue({
      data: { code: 0, message: 'success', data: { ...profile, ...request } },
    });

    await expect(updateProfile(request)).resolves.toEqual({ ...profile, ...request });
    expect(http.put).toHaveBeenCalledWith('/me/profile', request);
  });

  it('changes the current password', async () => {
    const request: PasswordChangeRequest = {
      currentPassword: 'current-password',
      newPassword: 'new-strong-password',
    };
    vi.mocked(http.patch).mockResolvedValue({
      data: { code: 0, message: 'success', data: null },
    });

    await expect(changePassword(request)).resolves.toBeUndefined();
    expect(http.patch).toHaveBeenCalledWith('/me/password', request);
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
