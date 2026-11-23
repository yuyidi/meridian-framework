import { beforeEach, describe, expect, it, vi } from 'vitest';
import { login, logout, refresh } from './auth';
import { http } from './http';
import type { LoginResponse } from './types';

vi.mock('./http', () => ({ http: { post: vi.fn() } }));

const loginResponse: LoginResponse = {
  accessToken: 'access-token',
  expiresIn: 900,
  user: { id: '1', username: 'admin', nickname: 'Administrator', roles: ['ADMIN'] },
};

describe('auth api', () => {
  beforeEach(() => {
    vi.mocked(http.post).mockReset();
  });

  it('posts credentials and unwraps the required login session', async () => {
    vi.mocked(http.post).mockResolvedValue({
      data: { code: 0, message: 'success', data: loginResponse },
    });

    await expect(login('admin', 'password')).resolves.toEqual(loginResponse);
    expect(http.post).toHaveBeenCalledWith('/auth/login', { username: 'admin', password: 'password' });
  });

  it('posts the refresh marker and unwraps the required refresh session', async () => {
    vi.mocked(http.post).mockResolvedValue({
      data: { code: 0, message: 'success', data: loginResponse },
    });

    await expect(refresh()).resolves.toEqual(loginResponse);
    expect(http.post).toHaveBeenCalledWith('/auth/refresh', undefined, {
      headers: { 'X-Meridian-Refresh': '1' },
    });
  });

  it('rejects a successful login result without a session', async () => {
    vi.mocked(http.post).mockResolvedValue({
      data: { code: 0, message: 'missing session', data: null },
    });

    await expect(login('admin', 'password')).rejects.toThrow('missing session');
  });

  it('posts the refresh marker for logout', async () => {
    vi.mocked(http.post).mockResolvedValue({
      data: { code: 0, message: 'success', data: null },
    });

    await expect(logout()).resolves.toBeUndefined();
    expect(http.post).toHaveBeenCalledWith('/auth/logout', undefined, {
      headers: { 'X-Meridian-Refresh': '1' },
    });
  });
});
