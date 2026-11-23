import { ref } from 'vue';
import { defineStore } from 'pinia';
import { loadMenus, loadPermissions, loadProfile } from '@/api/me';
import type { MenuNode, ProfileResponse } from '@/api/types';

export const usePermissionStore = defineStore('permission', () => {
  const menus = ref<MenuNode[]>([]);
  const permissions = ref<string[]>([]);
  const roleCodes = ref<string[]>([]);
  const loaded = ref(false);

  let loadCurrentUserRequest: Promise<ProfileResponse | undefined> | null = null;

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

    if (!loadCurrentUserRequest) {
      const request = (async () => {
        const profile = await loadProfile();
        const [menuNodes, permissionCodes] = await Promise.all([loadMenus(), loadPermissions()]);
        setAuthorizationData(menuNodes, permissionCodes, profile.roles);

        return profile;
      })();

      loadCurrentUserRequest = request;
      try {
        return await request;
      } finally {
        if (loadCurrentUserRequest === request) {
          loadCurrentUserRequest = null;
        }
      }
    }

    return loadCurrentUserRequest;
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
