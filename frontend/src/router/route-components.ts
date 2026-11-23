import { markRaw, type Component } from 'vue';
import WorkbenchPage from '@/modules/dashboard/WorkbenchPage.vue';
import ProfilePage from '@/modules/profile/ProfilePage.vue';
import SystemPlaceholderPage from '@/modules/system/SystemPlaceholderPage.vue';

export const authorizationComponentMap = new Map<string, Component>([
  ['dashboard/workbench', markRaw(WorkbenchPage)],
  ['profile/index', markRaw(ProfilePage)],
  ['system/users/index', markRaw(SystemPlaceholderPage)],
  ['system/roles/index', markRaw(SystemPlaceholderPage)],
  ['system/menus/index', markRaw(SystemPlaceholderPage)],
  ['system/orgs/index', markRaw(SystemPlaceholderPage)],
]);

export function resolveAuthorizationComponent(componentKey: string | null): Component {
  if (!componentKey) {
    return WorkbenchPage;
  }

  return authorizationComponentMap.get(componentKey) ?? WorkbenchPage;
}

export const knownAuthorizationRoutePaths = new Set<string>([
  '/',
  '/profile',
  '/system/users',
  '/system/roles',
  '/system/menus',
  '/system/orgs',
]);
