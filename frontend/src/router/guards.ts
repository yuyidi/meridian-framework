import { markRaw, type Component } from 'vue';
import type { RouteLocationNormalized, RouteLocationRaw } from 'vue-router';
import WorkbenchPage from '@/modules/dashboard/WorkbenchPage.vue';
import { refreshAuthorization } from '@/lib/http-client';
import { useAuthStore } from '@/stores/auth-store';
import { usePermissionStore } from '@/stores/permission-store';
import { useUserStore } from '@/stores/user-store';

const componentMap = new Map<string, Component>([
  ['WorkbenchPage', markRaw(WorkbenchPage)],
]);

export function mapComponentKey(componentKey: string): Component {
  return componentMap.get(componentKey) ?? WorkbenchPage;
}

export async function authGuard(to: RouteLocationNormalized): Promise<boolean | RouteLocationRaw> {
  const auth = useAuthStore();
  const user = useUserStore();
  const permissions = usePermissionStore();

  if (to.path === '/login') {
    return auth.isAuthenticated ? { path: '/' } : true;
  }

  if (!auth.isAuthenticated) {
    try {
      await refreshAuthorization();
    } catch {
      return { path: '/login', query: { redirect: to.fullPath } };
    }

    if (!auth.isAuthenticated) {
      return { path: '/login', query: { redirect: to.fullPath } };
    }
  }

  if (!permissions.loaded) {
    try {
      await permissions.loadCurrentUser();
    } catch {
      auth.clearSession();
      user.clearUser();
      permissions.clear();
      return { path: '/login' };
    }
  }

  return true;
}
