import { ref } from 'vue';
import { defineStore } from 'pinia';
import { loadMenus, loadPermissions, loadProfile } from '@/api/me';
import type { MenuNode, ProfileResponse } from '@/api/types';

export const usePermissionStore = defineStore('permission', () => {
  const menus = ref<MenuNode[]>([]);
  const permissions = ref<string[]>([]);
  const roleCodes = ref<string[]>([]);
  const loaded = ref(false);

  function setMenus(value: MenuNode[]) {
    menus.value = value;
  }

  function setPermissions(value: string[]) {
    permissions.value = value;
  }

  function setRoleCodes(value: string[]) {
    roleCodes.value = value;
  }

  function setAuthorizationData(menuNodes: MenuNode[], permissionCodes: string[], roles: string[]) {
    setMenus(menuNodes);
    setPermissions(permissionCodes);
    setRoleCodes(roles);
    loaded.value = true;
  }

  async function loadCurrentUser(): Promise<ProfileResponse | undefined> {
    if (loaded.value) {
      return undefined;
    }

    const profile = await loadProfile();
    const [menuNodes, permissionCodes] = await Promise.all([loadMenus(), loadPermissions()]);
    setAuthorizationData(menuNodes, permissionCodes, profile.roles);

    return profile;
  }

  function clear() {
    menus.value = [];
    permissions.value = [];
    roleCodes.value = [];
    loaded.value = false;
  }

  return {
    menus,
    permissions,
    roleCodes,
    loaded,
    setMenus,
    setPermissions,
    setRoleCodes,
    setAuthorizationData,
    loadCurrentUser,
    clear,
  };
});
