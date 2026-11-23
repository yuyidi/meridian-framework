import type { RouteLocationNormalized, RouteLocationRaw, Router } from 'vue-router';
import { refreshAuthorization } from '@/lib/http-client';
import { useAuthStore } from '@/stores/auth-store';
import { usePermissionStore } from '@/stores/permission-store';
import { useUserStore } from '@/stores/user-store';
import {
  knownAuthorizationRoutePaths,
  resolveAuthorizationComponent,
} from './route-components';
import type { MenuNode } from '@/api/types';

const registeredAuthorizationRouteNames = new Set<string>();

export function registerAuthorizationRoutes(router: Router): boolean {
  const permissions = usePermissionStore();
  let registeredRoute = false;

  function visit(nodes: MenuNode[]) {
    for (const menu of nodes) {
      const routeName = `authorization-${menu.id}`;
      if (menu.type === 2 && menu.routePath && !registeredAuthorizationRouteNames.has(routeName)) {
        router.addRoute('app', {
          path: menu.routePath,
          name: routeName,
          component: resolveAuthorizationComponent(menu.componentKey),
          meta: {
            permission: menu.permission ?? null,
            title: menu.name,
          },
        });
        registeredAuthorizationRouteNames.add(routeName);
        registeredRoute = true;
      }

      visit(menu.children);
    }
  }

  visit(permissions.visibleNavigationMenus);
  return registeredRoute;
}

export async function authGuard(
  to: RouteLocationNormalized,
  router?: Router,
): Promise<boolean | RouteLocationRaw> {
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

  if (router && registerAuthorizationRoutes(router)) {
    return to.fullPath;
  }

  const requiredPermission = to.meta.permission;
  if (typeof requiredPermission === 'string' && !permissions.hasPermission(requiredPermission)) {
    return { path: '/403' };
  }

  if (router && knownAuthorizationRoutePaths.has(to.path)) {
    const isCatchAll = to.matched.length === 1 && to.name === 'not-found';
    const isAppShellOnly = to.matched.length === 1 && to.name === 'app';
    if (isCatchAll || isAppShellOnly) {
      return { path: '/403' };
    }
  }

  return true;
}
