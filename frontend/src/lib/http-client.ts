import axios, { AxiosError, AxiosHeaders, type AxiosResponse, type InternalAxiosRequestConfig } from 'axios';
import type { Router } from 'vue-router';
import type { ApiResult } from '@/api/types';

interface AuthenticatedRequestConfig extends InternalAxiosRequestConfig {
  _retry?: boolean;
}

export const http = axios.create({
  baseURL: '/api',
  timeout: 10000,
  headers: { 'Content-Type': 'application/json' },
  withCredentials: true,
});

export class ApiError extends Error {
  readonly status: number;
  readonly code: string | number;
  readonly traceId: string | null;

  constructor(status: number, code: string | number, message: string, traceId?: string | null) {
    super(message);
    this.name = 'ApiError';
    this.status = status;
    this.code = code;
    this.traceId = traceId ?? null;
  }
}

export class PermissionError extends Error {
  readonly code = 'AUTH_1003';

  constructor(message = 'Permission denied') {
    super(message);
    this.name = 'PermissionError';
  }
}

let unauthorizedRouter: Pick<Router, 'push'> | null = null;
let refreshPromise: Promise<void> | null = null;

function isAuthRequest(config: InternalAxiosRequestConfig): boolean {
  const url = config.url ?? '';
  return url === '/auth/login' || url === '/auth/refresh';
}

async function clearAuthorizationState(): Promise<void> {
  const [{ useAuthStore }, { useUserStore }, { usePermissionStore }] = await Promise.all([
    import('@/stores/auth-store'),
    import('@/stores/user-store'),
    import('@/stores/permission-store'),
  ]);

  useAuthStore().clearSession();
  useUserStore().clearUser();
  usePermissionStore().clear();
}

function redirectToLogin(): void {
  void unauthorizedRouter?.push('/login');
}

export function refreshAuthorization(): Promise<void> {
  if (refreshPromise) {
    return refreshPromise;
  }

  refreshPromise = import('@/api/auth')
    .then(({ refresh }) => refresh())
    .then(async (session) => {
      const [{ useAuthStore }, { useUserStore }] = await Promise.all([
        import('@/stores/auth-store'),
        import('@/stores/user-store'),
      ]);
      useAuthStore().setSession(session);
      useUserStore().setUser(session.user);
    })
    .catch(async (error: unknown) => {
      await clearAuthorizationState();
      throw error;
    })
    .finally(() => {
      refreshPromise = null;
    });

  return refreshPromise;
}

export function configureHttpInterceptors(router?: Pick<Router, 'push'>): void {
  unauthorizedRouter = router ?? null;
}

http.interceptors.request.use(async (config) => {
  const { useAuthStore } = await import('@/stores/auth-store');
  const auth = useAuthStore();
  if (auth.accessToken) {
    config.headers.Authorization = `Bearer ${auth.accessToken}`;
  }
  return config;
});

http.interceptors.response.use(
  (response: AxiosResponse) => response,
  async (error: unknown) => {
    if (!(error instanceof AxiosError) || !error.response || !error.config) {
      throw error;
    }

    const config = error.config as AuthenticatedRequestConfig;
    const status = error.response.status;

    if (status === 403) {
      const result = error.response.data as ApiResult<unknown> | undefined;
      const code = result?.code ?? 'UNKNOWN_403';
      const message = result?.message || 'Request forbidden';
      if (code === 'AUTH_1003') {
        throw new PermissionError(result?.message || 'Permission denied');
      }
      throw new ApiError(status, code, message, result?.traceId);
    }

    if (status !== 401 || config._retry || isAuthRequest(config)) {
      throw error;
    }

    try {
      await refreshAuthorization();
    } catch (refreshError) {
      redirectToLogin();
      throw refreshError;
    }

    const retryConfig: AuthenticatedRequestConfig = {
      ...config,
      headers: AxiosHeaders.concat(config.headers),
    };
    retryConfig._retry = true;
    const { useAuthStore } = await import('@/stores/auth-store');
    const accessToken = useAuthStore().accessToken;
    if (accessToken) {
      retryConfig.headers.Authorization = `Bearer ${accessToken}`;
    }

    return http.request(retryConfig);
  },
);

configureHttpInterceptors();
