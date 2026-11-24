import { beforeEach, describe, expect, it, vi } from 'vitest';
import {
  assignUserRoles,
  changeUserStatus,
  createUser,
  deleteUser,
  getUserRoles,
  loadUser,
  loadUsers,
  resetUserPassword,
  updateUser,
} from './user';
import { http } from '../http';
import type { UserDetailResponse, UserPageResponse } from './types';

vi.mock('../http', () => ({
  http: {
    get: vi.fn(),
    post: vi.fn(),
    put: vi.fn(),
    patch: vi.fn(),
    delete: vi.fn(),
  },
}));

const pageUser: UserPageResponse = {
  id: '10',
  username: 'new.user',
  nickname: 'New User',
  email: 'n***@example.com',
  phone: '138****5678',
  orgId: '1',
  status: 1,
  createdAt: '2026-11-24T00:00:00',
};

const detail: UserDetailResponse = {
  id: '10',
  username: 'new.user',
  nickname: 'New User',
  email: 'n***@example.com',
  phone: '138****5678',
  orgId: '1',
  orgName: 'Meridian',
  status: 1,
  roleIds: ['2'],
  roleNames: ['USER'],
  lastLoginAt: null,
  createdAt: '2026-11-24T00:00:00',
  remark: null,
};

describe('user api', () => {
  beforeEach(() => {
    vi.mocked(http.get).mockReset();
    vi.mocked(http.post).mockReset();
    vi.mocked(http.put).mockReset();
    vi.mocked(http.patch).mockReset();
    vi.mocked(http.delete).mockReset();
  });

  it('loads a user page with normalized query parameters', async () => {
    vi.mocked(http.get).mockResolvedValue({
      data: {
        code: 0,
        message: 'success',
        data: { records: [pageUser], total: 1, page: 1, size: 20 },
      },
    });

    await expect(loadUsers({ page: 1, size: 20, keyword: 'new', status: 1 }))
      .resolves.toEqual({ records: [pageUser], total: 1, page: 1, size: 20 });
    expect(http.get).toHaveBeenCalledWith('/system/users', {
      params: { page: 1, size: 20, keyword: 'new', status: 1 },
    });
  });

  it('loads user detail', async () => {
    vi.mocked(http.get).mockResolvedValue({
      data: { code: 0, message: 'success', data: detail },
    });

    await expect(loadUser('10')).resolves.toEqual(detail);
    expect(http.get).toHaveBeenCalledWith('/system/users/10');
  });

  it('creates a user', async () => {
    const request = {
      username: 'new.user',
      nickname: 'New User',
      password: 'strong-password',
      email: 'new.user@example.com',
      phone: '13800005678',
      orgId: '1',
      roleIds: ['2'],
      status: 1,
      remark: null,
    };
    vi.mocked(http.post).mockResolvedValue({
      data: { code: 0, message: 'success', data: detail },
    });

    await expect(createUser(request)).resolves.toEqual(detail);
    expect(http.post).toHaveBeenCalledWith('/system/users', request);
  });

  it('updates a user without username or password', async () => {
    const request = {
      nickname: 'Updated User',
      email: 'updated@example.com',
      phone: '13800005678',
      orgId: '1',
      roleIds: ['2'],
      remark: null,
    };
    vi.mocked(http.put).mockResolvedValue({
      data: { code: 0, message: 'success', data: { ...detail, nickname: 'Updated User' } },
    });

    await expect(updateUser('10', request)).resolves.toMatchObject({ nickname: 'Updated User' });
    expect(http.put).toHaveBeenCalledWith('/system/users/10', request);
  });

  it('changes status, resets password, and deletes a user', async () => {
    vi.mocked(http.patch).mockResolvedValue({
      data: { code: 0, message: 'success', data: null },
    });

    await expect(changeUserStatus('10', 0)).resolves.toBeUndefined();
    expect(http.patch).toHaveBeenCalledWith('/system/users/10/status', { status: 0 });

    await expect(resetUserPassword('10', 'new-strong-password')).resolves.toBeUndefined();
    expect(http.patch).toHaveBeenCalledWith('/system/users/10/password', {
      password: 'new-strong-password',
    });

    vi.mocked(http.delete).mockResolvedValue({
      data: { code: 0, message: 'success', data: null },
    });
    await expect(deleteUser('10')).resolves.toBeUndefined();
    expect(http.delete).toHaveBeenCalledWith('/system/users/10');
  });

  it('gets and assigns user roles', async () => {
    vi.mocked(http.get).mockResolvedValue({
      data: { code: 0, message: 'success', data: { userId: '10', roleIds: ['2'] } },
    });

    await expect(getUserRoles('10')).resolves.toEqual({ userId: '10', roleIds: ['2'] });
    expect(http.get).toHaveBeenCalledWith('/system/users/10/roles');

    vi.mocked(http.put).mockResolvedValue({
      data: { code: 0, message: 'success', data: null },
    });

    await expect(assignUserRoles('10', ['2', '3'])).resolves.toBeUndefined();
    expect(http.put).toHaveBeenCalledWith('/system/users/10/roles', { roleIds: ['2', '3'] });
  });
});
