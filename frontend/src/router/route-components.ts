import { markRaw, type Component } from 'vue';
import WorkbenchPage from '@/modules/dashboard/WorkbenchPage.vue';
import ProfilePage from '@/modules/profile/ProfilePage.vue';
import UserManagementPage from '@/modules/system/UserManagementPage.vue';
import RoleManagementPage from '@/modules/system/RoleManagementPage.vue';
import MenuManagementPage from '@/modules/system/MenuManagementPage.vue';
import OrganizationManagementPage from '@/modules/system/OrganizationManagementPage.vue';
import DictManagementPage from '@/modules/system/DictManagementPage.vue';
import ConfigPage from '@/modules/system/ConfigPage.vue';
import LoginLogPage from '@/modules/system/LoginLogPage.vue';
import OperationLogPage from '@/modules/system/OperationLogPage.vue';

export const authorizationComponentMap = new Map<string, Component>([
  ['dashboard/workbench', markRaw(WorkbenchPage)],
  ['profile/index', markRaw(ProfilePage)],
  ['system/users/index', markRaw(UserManagementPage)],
  ['system/roles/index', markRaw(RoleManagementPage)],
  ['system/menus/index', markRaw(MenuManagementPage)],
  ['system/orgs/index', markRaw(OrganizationManagementPage)],
  ['system/dicts/index', markRaw(DictManagementPage)],
  ['system/configs/index', markRaw(ConfigPage)],
  ['system/login-logs/index', markRaw(LoginLogPage)],
  ['system/operation-logs/index', markRaw(OperationLogPage)],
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
  '/system/dicts',
  '/system/configs',
  '/system/login-logs',
  '/system/operation-logs',
]);
