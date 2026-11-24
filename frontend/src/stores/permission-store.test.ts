import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';
import { loadMenus, loadPermissions, loadProfile } from '@/api/me';
import { usePermissionStore } from './permission-store';
import type { MenuNode, ProfileResponse } from '@/api/types';

vi.mock('@/api/me', () => ({
  loadProfile: vi.fn(),
  loadMenus: vi.fn(),
  loadPermissions: vi.fn(),
}));

const profile: ProfileResponse = {
  id: '1',
  username: 'admin',
  nickname: 'Administrator',
  email: 'admin@example.com',
  phone: '13800000000',
  roles: ['ADMIN'],
};

function createMenuNode(
  values: Partial<MenuNode> & Pick<MenuNode, 'id' | 'name' | 'type'>,
): MenuNode {
  return {
    parentId: null,
    routePath: `/route/${values.id}`,
    componentKey: `component-${values.id}`,
    permission: values.permission ?? null,
    icon: null,
    sort: 0,
    visible: true,
    children: [],
    ...values,
  };
}

const menus: MenuNode[] = [
  createMenuNode({
    id: 'menu-workbench',
    name: 'Workbench',
    type: 1,
    routePath: '/',
    componentKey: 'WorkbenchPage',
  }),
];

const navigationMenus: MenuNode[] = [
  createMenuNode({
    id: 'menu-system',
    name: 'System',
    type: 1,
    routePath: '/system',
    componentKey: null,
    sort: 100,
    children: [
      createMenuNode({
        id: 'menu-users',
        name: 'Users',
        type: 2,
        parentId: 'menu-system',
        sort: 101,
        children: [
          createMenuNode({
            id: 'button-create-user',
            name: 'Create User',
            type: 3,
            parentId: 'menu-users',
            sort: 110,
          }),
          createMenuNode({
            id: 'menu-user-roles',
            name: 'User Roles',
            type: 2,
            parentId: 'menu-users',
            sort: 111,
            visible: false,
          }),
          createMenuNode({
            id: 'menu-user-detail',
            name: 'User Detail',
            type: 2,
            parentId: 'menu-users',
            sort: 112,
          }),
        ],
      }),
      createMenuNode({
        id: 'menu-hidden-system',
        name: 'Hidden System',
        type: 1,
        parentId: 'menu-system',
        sort: 102,
        visible: false,
        children: [createMenuNode({
          id: 'menu-hidden-child',
          name: 'Hidden Child',
          type: 2,
          parentId: 'menu-hidden-system',
          sort: 103,
        })],
      }),
    ],
  }),
];

describe('permission store', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    vi.mocked(loadProfile).mockReset().mockResolvedValue(profile);
    vi.mocked(loadMenus).mockReset().mockResolvedValue(menus);
    vi.mocked(loadPermissions).mockReset().mockResolvedValue(['profile:self:view']);
  });

  it('starts unloaded with empty authorization data', () => {
    const store = usePermissionStore();

    expect(store.menus).toEqual([]);
    expect(store.permissions).toEqual([]);
    expect(store.roleCodes).toEqual([]);
    expect(store.loaded).toBe(false);
  });

  it('loads profile roles, menus, and permissions once', async () => {
    const store = usePermissionStore();

    await store.loadCurrentUser();

    expect(store.menus).toEqual(menus);
    expect(store.permissions).toEqual(['profile:self:view']);
    expect(store.roleCodes).toEqual(['ADMIN']);
    expect(store.loaded).toBe(true);

    await store.loadCurrentUser();

    expect(loadProfile).toHaveBeenCalledTimes(1);
    expect(loadMenus).toHaveBeenCalledTimes(1);
    expect(loadPermissions).toHaveBeenCalledTimes(1);
  });

  it('superadmin permissions still use the exact three-segment syntax', () => {
    const store = usePermissionStore();

    store.setAuthorizationData([], [], ['SUPER_ADMIN']);

    expect(store.isSuperAdmin).toBe(true);
    expect(store.hasPermission('system:user:list')).toBe(true);
    expect(store.hasPermission('profile:self:view')).toBe(true);
    expect(store.hasPermission('system:user')).toBe(false);
    expect(store.hasPermission('system:user:list:extra')).toBe(false);
    expect(store.hasPermission('System:user:list')).toBe(false);
    expect(store.hasPermission('system:user:list!')).toBe(false);
    expect(store.hasPermission('')).toBe(false);
  });

  it('ordinary user has only loaded permissions', () => {
    const store = usePermissionStore();

    store.setAuthorizationData(
      [],
      ['profile:self:view', 'system:user:list'],
      ['USER'],
    );

    expect(store.isSuperAdmin).toBe(false);
    expect(store.hasPermission('profile:self:view')).toBe(true);
    expect(store.hasPermission('system:user:list')).toBe(true);
    expect(store.hasPermission('system:role:list')).toBe(false);
  });

  it('role codes drive superadmin state', () => {
    const store = usePermissionStore();

    store.setAuthorizationData([], [], ['SUPER_ADMIN']);
    expect(store.isSuperAdmin).toBe(true);

    store.setRoleCodes(['USER']);
    expect(store.isSuperAdmin).toBe(false);
  });

  it('visibleNavigationMenus recursively excludes button and hidden menus', () => {
    const store = usePermissionStore();

    store.setMenus(navigationMenus);

    expect(store.visibleNavigationMenus).toEqual([
      {
        id: 'menu-system',
        parentId: null,
        name: 'System',
        type: 1,
        routePath: '/system',
        componentKey: null,
        permission: null,
        icon: null,
        sort: 100,
        visible: true,
        children: [
          {
            id: 'menu-users',
            parentId: 'menu-system',
            name: 'Users',
            type: 2,
            routePath: '/route/menu-users',
            componentKey: 'component-menu-users',
            permission: null,
            icon: null,
            sort: 101,
            visible: true,
            children: [
              {
                id: 'menu-user-detail',
                parentId: 'menu-users',
                name: 'User Detail',
                type: 2,
                routePath: '/route/menu-user-detail',
                componentKey: 'component-menu-user-detail',
                permission: null,
                icon: null,
                sort: 112,
                visible: true,
                children: [],
              },
            ],
          },
        ],
      },
    ]);
    expect(store.menus).toEqual(navigationMenus);
  });

  it('clears authorization data and flags', async () => {
    const store = usePermissionStore();
    store.setAuthorizationData(navigationMenus, ['profile:self:view'], ['SUPER_ADMIN']);

    store.clear();

    expect(store.menus).toEqual([]);
    expect(store.permissions).toEqual([]);
    expect(store.roleCodes).toEqual([]);
    expect(store.loaded).toBe(false);
    expect(store.isSuperAdmin).toBe(false);
    expect(store.hasPermission('profile:self:view')).toBe(false);
  });
});
