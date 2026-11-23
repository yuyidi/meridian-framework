import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';
import type { RouteLocationNormalized } from 'vue-router';
import { login } from '@/api/auth';
import { loadMenus, loadPermissions, loadProfile } from '@/api/me';
import { useAuthStore } from '@/stores/auth-store';
import { usePermissionStore } from '@/stores/permission-store';
import { useUserStore } from '@/stores/user-store';
import WorkbenchPage from '@/modules/dashboard/WorkbenchPage.vue';
import { authGuard, mapComponentKey } from './guards';
import type { LoginResponse, MenuNode } from '@/api/types';

vi.mock('@/api/auth', () => ({ login: vi.fn() }));
vi.mock('@/api/me', () => ({
  loadProfile: vi.fn(),
  loadMenus: vi.fn(),
  loadPermissions: vi.fn(),
}));

const session: LoginResponse = {
  accessToken: 'access-token',
  expiresIn: 900,
  user: { id: '1', username: 'admin', nickname: 'Administrator', roles: ['ADMIN'] },
};

const menus: MenuNode[] = [{
  id: 'menu-workbench',
  parentId: null,
  name: 'Workbench',
  type: 1,
  routePath: '/',
  componentKey: 'UnknownPage',
  icon: null,
  sort: 0,
  visible: true,
  children: [],
}];

function route(path: string): RouteLocationNormalized {
  return {
    fullPath: path,
    hash: '',
    matched: [],
    meta: {},
    name: undefined,
    params: {},
    path,
    query: {},
    redirectedFrom: undefined,
  } as RouteLocationNormalized;
}

describe('router auth guard', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    vi.mocked(login).mockReset().mockResolvedValue(session);
    vi.mocked(loadProfile).mockReset().mockResolvedValue({
      id: '1',
      username: 'admin',
      nickname: 'Administrator',
      roles: ['ADMIN'],
    });
    vi.mocked(loadMenus).mockReset().mockResolvedValue(menus);
    vi.mocked(loadPermissions).mockReset().mockResolvedValue(['profile:view']);
  });

  it('redirects an unauthenticated protected visit to login with the return location', async () => {
    await expect(authGuard(route('/'))).resolves.toEqual({
      path: '/login',
      query: { redirect: '/' },
    });
  });

  it('redirects an authenticated login visit to the workbench', async () => {
    useAuthStore().setSession(session);

    await expect(authGuard(route('/login'))).resolves.toEqual({ path: '/' });
  });

  it('loads authorization data once for concurrent protected guards', async () => {
    useAuthStore().setSession(session);

    await Promise.all([
      authGuard(route('/')),
      authGuard(route('/reports')),
    ]);

    const permissions = usePermissionStore();
    expect(permissions.loaded).toBe(true);
    expect(permissions.menus).toEqual(menus);
    expect(permissions.permissions).toEqual(['profile:view']);
    expect(permissions.roleCodes).toEqual(['ADMIN']);
    expect(loadProfile).toHaveBeenCalledTimes(1);
    expect(loadMenus).toHaveBeenCalledTimes(1);
    expect(loadPermissions).toHaveBeenCalledTimes(1);
  });

  it('clears authorization state and redirects to login when loading fails', async () => {
    useAuthStore().setSession(session);
    useUserStore().setUser(session.user);
    vi.mocked(loadProfile).mockRejectedValueOnce(new Error('current user unavailable'));

    await expect(authGuard(route('/'))).resolves.toEqual({ path: '/login' });

    const auth = useAuthStore();
    const user = useUserStore();
    const permissions = usePermissionStore();
    expect(auth.isAuthenticated).toBe(false);
    expect(user.user).toBeNull();
    expect(permissions.loaded).toBe(false);
    expect(permissions.menus).toEqual([]);
    expect(permissions.permissions).toEqual([]);
    expect(permissions.roleCodes).toEqual([]);
  });

  it('maps unknown component keys to the workbench fallback', () => {
    expect(mapComponentKey('')).toBe(WorkbenchPage);
    expect(mapComponentKey('UnknownPage')).toBe(WorkbenchPage);
    expect(mapComponentKey('WorkbenchPage')).toBe(WorkbenchPage);
  });

  it('maps prototype-chain component keys to the workbench fallback', () => {
    expect(mapComponentKey('constructor')).toBe(WorkbenchPage);
    expect(mapComponentKey('__proto__')).toBe(WorkbenchPage);
  });
});
