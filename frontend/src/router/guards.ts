import { markRaw, type Component } from 'vue';
import type { RouteLocationNormalized, RouteLocationRaw } from 'vue-router';
import WorkbenchPage from '@/modules/dashboard/WorkbenchPage.vue';
import { useAuthStore } from '@/stores/auth-store';
import { usePermissionStore } from '@/stores/permission-store';
import { useUserStore } from '@/stores/user-store';

const componentMap: Record<string, Component> = {
  WorkbenchPage: markRaw(WorkbenchPage),
};

export function mapComponentKey(componentKey: string): Component {
  return componentMap[componentKey] ?? WorkbenchPage;
}

export async function authGuard(to: RouteLocationNormalized): Promise<boolean | RouteLocationRaw> {
  const auth = useAuthStore();
  const user = useUserStore();
  const permissions = usePermissionStore();

  if (to.path === '/login') {
    return auth.isAuthenticated ? { path: '/' } : true;
  }

  if (!auth.isAuthenticated) {
    return { path: '/login', query: { redirect: to.fullPath } };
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
