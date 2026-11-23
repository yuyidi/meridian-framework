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
  roles: ['ADMIN'],
};

const menus: MenuNode[] = [{
  id: 'menu-workbench',
  parentId: null,
  name: 'Workbench',
  type: 1,
  routePath: '/',
  componentKey: 'WorkbenchPage',
  icon: null,
  sort: 0,
  visible: true,
  children: [],
}];

describe('permission store', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    vi.mocked(loadProfile).mockReset().mockResolvedValue(profile);
    vi.mocked(loadMenus).mockReset().mockResolvedValue(menus);
    vi.mocked(loadPermissions).mockReset().mockResolvedValue(['profile:view']);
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
    expect(store.permissions).toEqual(['profile:view']);
    expect(store.roleCodes).toEqual(['ADMIN']);
    expect(store.loaded).toBe(true);

    await store.loadCurrentUser();

    expect(loadProfile).toHaveBeenCalledTimes(1);
    expect(loadMenus).toHaveBeenCalledTimes(1);
    expect(loadPermissions).toHaveBeenCalledTimes(1);
  });

  it('clears authorization data', async () => {
    const store = usePermissionStore();
    await store.loadCurrentUser();

    store.clear();

    expect(store.menus).toEqual([]);
    expect(store.permissions).toEqual([]);
    expect(store.roleCodes).toEqual([]);
    expect(store.loaded).toBe(false);
  });
});
