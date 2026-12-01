import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';
import { mount } from '@vue/test-utils';
import { createMemoryHistory, createRouter, type RouteLocationNormalized, type Router } from 'vue-router';
import type { Component } from 'vue';
import { refresh } from '@/api/auth';
import { loadMenus, loadPermissions, loadProfile } from '@/api/me';
import { useAuthStore } from '@/stores/auth-store';
import { usePermissionStore } from '@/stores/permission-store';
import { useUserStore } from '@/stores/user-store';
import AppShell from '@/layouts/AppShell.vue';
import AppMenu from '@/components/business/AppMenu.vue';
import WorkbenchPage from '@/modules/dashboard/WorkbenchPage.vue';
import ProfilePage from '@/modules/profile/ProfilePage.vue';
import UserManagementPage from '@/modules/system/UserManagementPage.vue';
import RoleManagementPage from '@/modules/system/RoleManagementPage.vue';
import MenuManagementPage from '@/modules/system/MenuManagementPage.vue';
import OrganizationManagementPage from '@/modules/system/OrganizationManagementPage.vue';
import ConfigPage from '@/modules/system/ConfigPage.vue';
import LoginLogPage from '@/modules/system/LoginLogPage.vue';
import OperationLogPage from '@/modules/system/OperationLogPage.vue';
import DictManagementPage from '@/modules/system/DictManagementPage.vue';
import ForbiddenPage from '@/pages/ForbiddenPage.vue';
import NotFoundPage from '@/pages/NotFoundPage.vue';
import {
  authorizationComponentMap,
  knownAuthorizationRoutePaths,
  resolveAuthorizationComponent,
} from './route-components';
import { authGuard, registerAuthorizationRoutes } from './guards';
import type { LoginResponse, MenuNode } from '@/api/types';

vi.mock('@/api/auth', () => ({ refresh: vi.fn() }));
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

const profile = {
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
  componentKey: 'UnknownPage',
  permission: null,
  icon: null,
  sort: 0,
  visible: true,
  children: [],
}];

type MenuNodePermission = MenuNode['permission'];
type IsRequiredNullablePermission = undefined extends MenuNodePermission
  ? false
  : (null extends MenuNodePermission ? true : false);
type AssertRequiredNullablePermission<T extends true> = T;
type MenuNodePermissionIsRequiredNullable = AssertRequiredNullablePermission<IsRequiredNullablePermission>;

type AuthorizationMenu = Partial<MenuNode> & Pick<MenuNode, 'id' | 'name' | 'type'>;

function menu(values: AuthorizationMenu): MenuNode {
  return {
    parentId: null,
    routePath: null,
    componentKey: null,
    permission: null,
    icon: null,
    sort: 0,
    visible: true,
    children: [],
    ...values,
  } as MenuNode;
}

function route(path: string, values: Partial<RouteLocationNormalized> = {}): RouteLocationNormalized {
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
    ...values,
  } as RouteLocationNormalized;
}

function createAuthorizationRouter(): Router {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/login', name: 'login', component: { template: '<div />' } },
      { path: '/', name: 'app', component: AppShell, children: [] },
      { path: '/403', name: 'forbidden', component: ForbiddenPage },
      { path: '/:pathMatch(.*)*', name: 'not-found', component: NotFoundPage },
    ],
  });
  router.beforeEach(async (to) => authGuard(to, router));
  return router;
}

function createDisplayRouter() {
  return createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/', name: 'display-root', component: { template: '<div />' } },
      { path: '/profile', name: 'display-profile', component: { template: '<div />' } },
      {
        path: '/system/users',
        name: 'display-users',
        component: { template: '<div />' },
        meta: { title: 'Users' },
        children: [{ path: 'detail', name: 'display-user-detail', component: { template: '<div />' } }],
      },
      { path: '/403', name: 'display-forbidden', component: { template: '<div />' } },
      { path: '/404', name: 'display-not-found', component: { template: '<div />' } },
    ],
  });
}

function routeNames(router: Router): string[] {
  return router.getRoutes()
    .map((matchedRoute) => String(matchedRoute.name))
    .filter((name) => name.startsWith('authorization-'))
    .sort();
}

function routeComponents(router: Router, path: string): Array<Component | Record<string, unknown>> {
  return router.getRoutes()
    .filter((matchedRoute) => matchedRoute.path === path)
    .map((matchedRoute) => matchedRoute.components?.default)
    .filter((component): component is Component | Record<string, unknown> => Boolean(component));
}

describe('router auth guard', () => {
  it('requires the menu permission contract to be nullable rather than optional', () => {
    const requiredNullablePermission: MenuNodePermissionIsRequiredNullable = true;

    expect(requiredNullablePermission).toBe(true);
  });

  beforeEach(() => {
    setActivePinia(createPinia());
    vi.mocked(refresh).mockReset().mockResolvedValue(session);
    vi.mocked(loadProfile).mockReset().mockResolvedValue(profile);
    vi.mocked(loadMenus).mockReset().mockResolvedValue(menus);
    vi.mocked(loadPermissions).mockReset().mockResolvedValue(['profile:self:view']);
  });

  it('restores a session from the refresh cookie and loads authorization data after reload', async () => {
    await expect(authGuard(route('/reports?x=1'))).resolves.toBe(true);

    const auth = useAuthStore();
    const user = useUserStore();
    const permissions = usePermissionStore();
    expect(auth.accessToken).toBe('access-token');
    expect(auth.expiresAt).toBeGreaterThan(0);
    expect(user.user).toEqual(session.user);
    expect(permissions.loaded).toBe(true);
    expect(permissions.menus).toEqual(menus);
    expect(permissions.permissions).toEqual(['profile:self:view']);
    expect(permissions.roleCodes).toEqual(['ADMIN']);
    expect(refresh).toHaveBeenCalledTimes(1);
    expect(loadProfile).toHaveBeenCalledTimes(1);
    expect(loadMenus).toHaveBeenCalledTimes(1);
    expect(loadPermissions).toHaveBeenCalledTimes(1);
  });

  it('clears authorization state and redirects to login when the refresh cookie is missing or invalid', async () => {
    vi.mocked(refresh).mockRejectedValueOnce(new Error('refresh cookie unavailable'));
    useUserStore().setUser(session.user);
    usePermissionStore().setAuthorizationData([], ['profile:self:view'], ['ADMIN']);

    await expect(authGuard(route('/reports?x=1'))).resolves.toEqual({
      path: '/login',
      query: { redirect: '/reports?x=1' },
    });

    const auth = useAuthStore();
    const user = useUserStore();
    const permissions = usePermissionStore();
    expect(auth.isAuthenticated).toBe(false);
    expect(user.user).toBeNull();
    expect(permissions.loaded).toBe(false);
    expect(permissions.menus).toEqual([]);
    expect(permissions.permissions).toEqual([]);
    expect(permissions.roleCodes).toEqual([]);
    expect(loadProfile).not.toHaveBeenCalled();
  });

  it('does not attempt restoration on an unauthenticated login visit', async () => {
    await expect(authGuard(route('/login'))).resolves.toBe(true);

    expect(refresh).not.toHaveBeenCalled();
  });

  it('shares one restoration request between concurrent protected navigations', async () => {
    let releaseRefresh: ((value: LoginResponse) => void) | undefined;
    const refreshStarted = new Promise<void>((resolve) => {
      vi.mocked(refresh).mockImplementationOnce(() => new Promise((resolveRefresh) => {
        resolve();
        releaseRefresh = resolveRefresh;
      }));
    });

    const navigations = Promise.all([
      authGuard(route('/')),
      authGuard(route('/reports')),
    ]);
    await refreshStarted;
    releaseRefresh?.(session);

    await expect(navigations).resolves.toEqual([true, true]);
    expect(refresh).toHaveBeenCalledTimes(1);
    expect(loadProfile).toHaveBeenCalledTimes(1);
    expect(loadMenus).toHaveBeenCalledTimes(1);
    expect(loadPermissions).toHaveBeenCalledTimes(1);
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
    expect(permissions.permissions).toEqual(['profile:self:view']);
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

  it('maps local component keys and falls unknown keys back to Workbench', () => {
    expect(authorizationComponentMap.get('dashboard/workbench')).toBe(WorkbenchPage);
    expect(authorizationComponentMap.get('profile/index')).toBe(ProfilePage);
    expect(authorizationComponentMap.get('system/users/index')).toBe(UserManagementPage);
    expect(authorizationComponentMap.get('system/roles/index')).toBe(RoleManagementPage);
    expect(authorizationComponentMap.get('system/menus/index')).toBe(MenuManagementPage);
    expect(authorizationComponentMap.get('system/orgs/index')).toBe(OrganizationManagementPage);
    expect(authorizationComponentMap.get('system/configs/index')).toBe(ConfigPage);
    expect(authorizationComponentMap.get('system/login-logs/index')).toBe(LoginLogPage);
    expect(authorizationComponentMap.get('system/operation-logs/index')).toBe(OperationLogPage);
    expect(authorizationComponentMap.get('system/dicts/index')).toBe(DictManagementPage);
    expect(resolveAuthorizationComponent('system/configs/index')).toBe(ConfigPage);
    expect(resolveAuthorizationComponent('system/login-logs/index')).toBe(LoginLogPage);
    expect(resolveAuthorizationComponent('system/operation-logs/index')).toBe(OperationLogPage);
    expect(resolveAuthorizationComponent('profile/index')).toBe(ProfilePage);
    expect(resolveAuthorizationComponent('system/dicts/index')).toBe(DictManagementPage);
    expect(knownAuthorizationRoutePaths.has('/system/configs')).toBe(true);
    expect(knownAuthorizationRoutePaths.has('/system/dicts')).toBe(true);
    expect(knownAuthorizationRoutePaths.has('/system/login-logs')).toBe(true);
    expect(knownAuthorizationRoutePaths.has('/system/operation-logs')).toBe(true);
    expect(resolveAuthorizationComponent('UnknownPage')).toBe(WorkbenchPage);
    expect(resolveAuthorizationComponent(null)).toBe(WorkbenchPage);
  });

  it('registers visible page routes once and excludes directory and button records', () => {
    const router = createAuthorizationRouter();
    usePermissionStore().setAuthorizationData([
      menu({
        id: 'registration-directory',
        name: 'Root',
        type: 1,
        routePath: '/root',
        children: [
          menu({
            id: 'registration-workbench',
            name: 'Workbench',
            type: 2,
            routePath: '/',
            componentKey: 'dashboard/workbench',
          }),
          menu({
            id: 'registration-profile',
            name: 'Profile',
            type: 2,
            routePath: '/profile',
            componentKey: 'profile/index',
            permission: 'profile:self:view',
          }),
          menu({
            id: 'registration-button',
            name: 'Create',
            type: 3,
            routePath: '/registration-button',
            componentKey: 'profile/index',
          }),
          menu({
            id: 'registration-null-path',
            name: 'Missing path',
            type: 2,
            routePath: null,
            componentKey: 'profile/index',
          }),
        ],
      }),
    ], ['profile:self:view'], ['ADMIN']);

    expect(registerAuthorizationRoutes(router)).toBe(true);
    expect(routeNames(router)).toEqual([
      'authorization-registration-profile',
      'authorization-registration-workbench',
    ]);
    expect(routeComponents(router, '/profile')).toEqual([ProfilePage]);
    expect(router.getRoutes().find((matchedRoute) => matchedRoute.name === 'authorization-registration-profile')?.meta.permission)
      .toBe('profile:self:view');

    const names = routeNames(router);
    expect(registerAuthorizationRoutes(router)).toBe(false);
    expect(routeNames(router)).toEqual(names);
  });

  it('consumes permissions delivered by the menus endpoint as route metadata', async () => {
    const router = createAuthorizationRouter();
    useAuthStore().setSession(session);
    const permissionMenu = menu({
      id: 'api-profile',
      name: 'Profile',
      type: 2,
      routePath: '/profile',
      componentKey: 'profile/index',
      permission: 'profile:self:view',
    });
    vi.mocked(loadMenus).mockResolvedValueOnce([permissionMenu]);
    vi.mocked(loadPermissions).mockResolvedValueOnce([]);

    await router.push('/profile');

    expect(loadMenus).toHaveBeenCalledWith();
    expect(router.currentRoute.value.path).toBe('/403');
  });

  it('allows a dynamic route without required permission and matches its local component directly', async () => {
    const router = createAuthorizationRouter();
    useAuthStore().setSession(session);
    usePermissionStore().setAuthorizationData([
      menu({
        id: 'guard-workbench',
        name: 'Workbench',
        type: 2,
        routePath: '/',
        componentKey: 'dashboard/workbench',
      }),
    ], [], ['ADMIN']);

    await router.push('/');

    expect(router.currentRoute.value.name).toBe('authorization-guard-workbench');
    expect(router.currentRoute.value.meta.permission).toBeNull();
    expect(router.currentRoute.value.matched[1]?.components?.default ?? null).toBe(WorkbenchPage);
  });

  it('redirects a dynamic route with a missing permission to forbidden', async () => {
    const router = createAuthorizationRouter();
    useAuthStore().setSession(session);
    usePermissionStore().setAuthorizationData([
      menu({
        id: 'guard-profile',
        name: 'Profile',
        type: 2,
        routePath: '/profile',
        componentKey: 'profile/index',
        permission: 'profile:self:view',
      }),
    ], [], ['USER']);

    await router.push('/profile');

    expect(router.currentRoute.value.path).toBe('/403');
  });

  it('treats a known authorization path omitted from user routes as forbidden', async () => {
    const router = createAuthorizationRouter();
    useAuthStore().setSession(session);
    usePermissionStore().setAuthorizationData([
      menu({
        id: 'omitted-workbench',
        name: 'Workbench',
        type: 2,
        routePath: '/',
        componentKey: 'dashboard/workbench',
      }),
    ], ['profile:self:view'], ['USER']);

    await router.push('/system/users');

    expect(router.currentRoute.value.path).toBe('/403');
  });

  it('keeps unknown unlisted paths on the not-found route', async () => {
    const router = createAuthorizationRouter();
    useAuthStore().setSession(session);
    usePermissionStore().setAuthorizationData([
      menu({
        id: 'unknown-workbench',
        name: 'Workbench',
        type: 2,
        routePath: '/',
        componentKey: 'dashboard/workbench',
      }),
    ], ['profile:self:view'], ['USER']);

    await router.push('/not-an-authorization-route');

    expect(router.currentRoute.value.name).toBe('not-found');
    expect(router.currentRoute.value.matched[0]?.components?.default ?? null).toBe(NotFoundPage);
    expect(knownAuthorizationRoutePaths.has('/not-an-authorization-route')).toBe(false);
  });

  it('renders navigation from the recursive visible menu tree', async () => {
    const router = createDisplayRouter();
    await router.push('/system/users/detail');
    usePermissionStore().setAuthorizationData([
      menu({
        id: 'nav-workbench',
        name: 'Workbench',
        type: 2,
        routePath: '/',
        componentKey: 'dashboard/workbench',
      }),
      menu({
        id: 'nav-directory',
        name: 'System',
        type: 1,
        children: [
          menu({
            id: 'nav-users',
            name: 'Users',
            type: 2,
            routePath: '/system/users',
            componentKey: 'system/users/index',
          }),
          menu({
            id: 'nav-hidden',
            name: 'Hidden',
            type: 2,
            routePath: '/hidden',
            visible: false,
          }),
          menu({
            id: 'nav-button',
            name: 'Create user',
            type: 3,
            routePath: '/system/users/create',
          }),
        ],
      }),
    ], ['profile:self:view'], ['USER']);

    const wrapper = mount(AppMenu, { global: { plugins: [router] } });

    expect(wrapper.findAll('a').map((link) => link.attributes('href'))).toEqual(['/', '/system/users']);
    expect(wrapper.text()).toContain('System');
    expect(wrapper.text()).not.toContain('Hidden');
    expect(wrapper.text()).not.toContain('Create user');
    expect(wrapper.findAll('a')[1].classes()).toContain('bg-surface-subtle');
  });

  it('styles the workbench link as active only at its exact root path', async () => {
    const router = createRouter({
      history: createMemoryHistory(),
      routes: [{
        path: '/',
        name: 'exact-root',
        component: { template: '<div />' },
        children: [{ path: 'profile', name: 'exact-profile-route', component: { template: '<div />' } }],
      }],
    });
    await router.push('/profile');
    usePermissionStore().setAuthorizationData([
      menu({
        id: 'exact-workbench',
        name: 'Workbench',
        type: 2,
        routePath: '/',
        componentKey: 'dashboard/workbench',
      }),
      menu({
        id: 'exact-profile',
        name: 'Profile',
        type: 2,
        routePath: '/profile',
        componentKey: 'profile/index',
      }),
    ], ['profile:self:view'], ['USER']);
    const wrapper = mount(AppMenu, { global: { plugins: [router] } });
    const [workbenchLink, profileLink] = wrapper.findAll('a');

    expect(workbenchLink.classes()).not.toContain('bg-surface-subtle');
    expect(workbenchLink.attributes('aria-current')).toBeUndefined();
    expect(profileLink.classes()).toContain('bg-surface-subtle');
    expect(profileLink.attributes('aria-current')).toBe('page');

    await router.push('/');
    expect(workbenchLink.classes()).toContain('bg-surface-subtle');
    expect(workbenchLink.attributes('aria-current')).toBe('page');
    expect(profileLink.classes()).not.toContain('bg-surface-subtle');
    expect(profileLink.attributes('aria-current')).toBeUndefined();
  });

  it('integrates the authorization menu into the app shell', async () => {
    const router = createDisplayRouter();
    await router.push('/');
    usePermissionStore().setAuthorizationData([
      menu({
        id: 'shell-profile',
        name: 'Profile',
        type: 2,
        routePath: '/profile',
        componentKey: 'profile/index',
      }),
    ], ['profile:self:view'], ['USER']);

    const wrapper = mount(AppShell, { global: { plugins: [router] } });

    expect(wrapper.findComponent(AppMenu).exists()).toBe(true);
    expect(wrapper.find('a[href="/profile"]').text()).toBe('Profile');
  });

  it('shows current profile information', async () => {
    const router = createDisplayRouter();
    await router.push('/profile');
    useUserStore().setUser(profile);
    const wrapper = mount(ProfilePage, { global: { plugins: [router] } });

    expect(wrapper.find('[data-testid="profile-nickname"]').text()).toBe('Administrator');
    expect(wrapper.find('[data-testid="profile-username"]').text()).toBe('admin');
    expect(wrapper.find('[data-testid="profile-id"]').text()).toBe('1');
    expect(wrapper.find('[data-testid="profile-roles"]').text()).toBe('ADMIN');
  });

  it('shows forbidden and not-found pages with workbench recovery actions', async () => {
    const router = createDisplayRouter();
    await router.push('/403');
    const forbidden = mount(ForbiddenPage, { global: { plugins: [router] } });
    await router.push('/404');
    const notFound = mount(NotFoundPage, { global: { plugins: [router] } });

    expect(forbidden.find('[data-testid="forbidden-title"]').text()).toBe('403');
    expect(forbidden.find('a[href="/"]').text()).toContain('工作台');
    expect(notFound.find('[data-testid="not-found-title"]').text()).toBe('404');
    expect(notFound.find('a[href="/"]').text()).toContain('工作台');
  });
});
