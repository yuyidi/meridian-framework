import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';
import axios, { AxiosError, type AxiosResponse, type InternalAxiosRequestConfig } from 'axios';
import type { Router } from 'vue-router';
import { ApiError, configureHttpInterceptors, http, PermissionError } from './http';
import { http as lowLevelHttp } from '@/lib/http-client';
import { useAuthStore } from '@/stores/auth-store';
import { usePermissionStore } from '@/stores/permission-store';
import { useUserStore } from '@/stores/user-store';
import type { LoginResponse } from './types';

const session: LoginResponse = {
  accessToken: 'refreshed-token',
  expiresIn: 900,
  user: { id: '1', username: 'admin', nickname: 'Administrator', roles: ['ADMIN'] },
};

const calls: InternalAxiosRequestConfig[] = [];

function success(data: unknown, config: InternalAxiosRequestConfig): AxiosResponse {
  return { data, status: 200, statusText: 'OK', headers: {}, config };
}

function failure(status: number, data: unknown, config: InternalAxiosRequestConfig): never {
  const response: AxiosResponse = { data, status, statusText: 'Error', headers: {}, config };
  throw new AxiosError(`Request failed with status code ${status}`, AxiosError.ERR_BAD_RESPONSE, config, {}, response);
}

function authorizationOf(config: InternalAxiosRequestConfig | undefined): string | undefined {
  return (config?.headers as Record<string, string | undefined> | undefined)?.Authorization;
}

function installAdapter(handler: (config: InternalAxiosRequestConfig) => Promise<AxiosResponse>): void {
  http.defaults.adapter = async (config) => {
    calls.push(config);
    return handler(config);
  };
}

describe('http authentication interceptors', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    calls.length = 0;
    configureHttpInterceptors();
  });

  afterEach(() => {
    vi.restoreAllMocks();
  });

  it('attaches the in-memory access token', async () => {
    const auth = useAuthStore();
    auth.setSession({ ...session, accessToken: 'current-token' });
    installAdapter(async (config) => success({ code: 0, message: 'success', data: null }, config));

    await http.get('/protected');

    expect(authorizationOf(calls[0])).toBe('Bearer current-token');
  });

  it('refreshes once and retries a 401 request with the new token', async () => {
    const auth = useAuthStore();
    auth.setSession({ ...session, accessToken: 'expired-token' });
    installAdapter(async (config) => {
      if (config.url === '/auth/refresh') {
        return success({ code: 0, message: 'success', data: session }, config);
      }
      if (authorizationOf(config) === 'Bearer expired-token') {
        return failure(401, { code: 'AUTH_1002', message: 'Authentication required', data: null }, config);
      }
      return success({ code: 0, message: 'success', data: 'protected' }, config);
    });

    const response = await http.get('/protected');
    expect(response.data).toEqual({ code: 0, message: 'success', data: 'protected' });
    expect(auth.accessToken).toBe('refreshed-token');
    expect(calls.map((config) => config.url)).toEqual(['/protected', '/auth/refresh', '/protected']);
    expect(authorizationOf(calls[0])).toBe('Bearer expired-token');
    expect(authorizationOf(calls[2])).toBe('Bearer refreshed-token');
  });

  it('does not retry an already retried request', async () => {
    installAdapter(async (config) => {
      if (config.url === '/auth/refresh') {
        return success({ code: 0, message: 'success', data: session }, config);
      }
      return failure(401, { code: 'AUTH_1002', message: 'Authentication required', data: null }, config);
    });

    await expect(http.get('/protected')).rejects.toMatchObject({ response: { status: 401 } });

    expect(calls.filter((config) => config.url === '/auth/refresh')).toHaveLength(1);
    expect(calls.filter((config) => config.url === '/protected')).toHaveLength(2);
  });

  it('shares one in-flight refresh between concurrent 401 requests', async () => {
    useAuthStore().setSession({ ...session, accessToken: 'expired-token' });
    let releaseRefresh: (() => void) | undefined;
    const refreshStarted = new Promise<void>((resolve) => {
      releaseRefresh = resolve;
    });
    const releaseRefreshed = new Promise<void>((resolveRefreshed) => {
      void refreshStarted.then(() => resolveRefreshed());
    });
    let initialRequests = 0;

    installAdapter(async (config) => {
      if (config.url === '/auth/refresh') {
        await releaseRefreshed;
        return success({ code: 0, message: 'success', data: session }, config);
      }
      if (authorizationOf(config) === 'Bearer expired-token') {
        initialRequests += 1;
        if (initialRequests === 3) {
          releaseRefresh?.();
        }
        return failure(401, { code: 'AUTH_1002', message: 'Authentication required', data: null }, config);
      }
      return success({ code: 0, message: 'success', data: 'protected' }, config);
    });

    const requests = [http.get('/first'), http.get('/second'), http.get('/third')];
    const responses = await Promise.all(requests);
    expect(responses.map(({ data }) => data)).toEqual([
      { code: 0, message: 'success', data: 'protected' },
      { code: 0, message: 'success', data: 'protected' },
      { code: 0, message: 'success', data: 'protected' },
    ]);

    expect(calls.filter((config) => config.url === '/auth/refresh')).toHaveLength(1);
    expect(calls.map((config) => config.url)).toEqual([
      '/first',
      '/second',
      '/third',
      '/auth/refresh',
      '/first',
      '/second',
      '/third',
    ]);
  });

  it('clears all auth state and redirects once when refresh fails', async () => {
    const router = { push: vi.fn() } as unknown as Router;
    configureHttpInterceptors(router);
    useAuthStore().setSession(session);
    useUserStore().setUser(session.user);
    const permissions = usePermissionStore();
    permissions.setAuthorizationData([], ['profile:self:view'], ['ADMIN']);

    installAdapter(async (config) => {
      if (config.url === '/auth/refresh') {
        return failure(401, { code: 'AUTH_1002', message: 'Refresh failed', data: null }, config);
      }
      return failure(401, { code: 'AUTH_1002', message: 'Authentication required', data: null }, config);
    });

    await expect(http.get('/protected')).rejects.toMatchObject({ response: { status: 401 } });

    expect(useAuthStore().isAuthenticated).toBe(false);
    expect(useUserStore().user).toBeNull();
    expect(permissions.loaded).toBe(false);
    expect(router.push).toHaveBeenCalledTimes(1);
    expect(router.push).toHaveBeenCalledWith('/login');
    expect(calls.filter((config) => config.url === '/auth/refresh')).toHaveLength(1);
  });

  it('rejects login and refresh failures without triggering a refresh', async () => {
    installAdapter(async (config) => failure(
      401,
      { code: 'AUTH_1002', message: 'Authentication failed', data: null },
      config,
    ));

    await expect(http.post('/auth/login', { username: 'admin', password: 'bad' }))
      .rejects.toMatchObject({ response: { status: 401 } });
    await expect(http.post('/auth/refresh', undefined, {
      headers: { 'X-Meridian-Refresh': '1' },
    })).rejects.toMatchObject({ response: { status: 401 } });

    expect(calls).toHaveLength(2);
    expect(calls.map((config) => config.url)).toEqual(['/auth/login', '/auth/refresh']);
    expect(useAuthStore().isAuthenticated).toBe(false);
  });

  it('normalizes 403 responses as permission errors', async () => {
    installAdapter(async (config) => failure(
      403,
      { code: 'AUTH_1003', message: 'Access denied', data: null },
      config,
    ));

    const error = await http.get('/protected').catch((caught: unknown) => caught);

    expect(error).toBeInstanceOf(PermissionError);
    expect(error).toMatchObject({ name: 'PermissionError', code: 'AUTH_1003', message: 'Access denied' });
    expect(calls).toHaveLength(1);
  });

  it('sends cookies for documented cross-origin deployments', () => {
    expect(http.defaults.withCredentials).toBe(true);
  });

  it.each([
    ['AUTH_1005', 'User is disabled'],
    ['AUTH_1006', 'Refresh confirmation is required'],
  ] as const)('preserves non-permission 403 code %s as a typed API error', async (code, message) => {
    installAdapter(async (config) => failure(
      403,
      { code, message, data: null, traceId: 'trace-123' },
      config,
    ));

    const error = await http.get('/protected').catch((caught: unknown) => caught);

    expect(error).toBeInstanceOf(ApiError);
    expect(error).toMatchObject({
      name: 'ApiError',
      status: 403,
      code,
      message,
      traceId: 'trace-123',
    });
  });

  it('exposes the interceptor-configured client through the public API boundary', () => {
    expect(http).toBe(lowLevelHttp);
  });

  it('uses an isolated Axios instance rather than the global Axios default', () => {
    expect(axios.defaults.baseURL).toBeUndefined();
    expect(http.defaults.baseURL).toBe('/api');
  });
});
