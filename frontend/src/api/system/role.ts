import { unwrapRequiredResult } from '@/lib/result';
import { http } from '../http';
import type {
  ApiResult,
  RoleCreateRequest,
  RoleDetailResponse,
  RoleDataScope,
  RoleMenuResponse,
  RoleSummaryResponse,
  RoleUpdateRequest,
} from './types';

export const ROLE_DATA_SCOPES = [
  'ALL',
  'ORG_AND_CHILDREN',
  'ORG_ONLY',
  'SELF',
] as const satisfies readonly RoleDataScope[];

export async function loadRoles(): Promise<RoleSummaryResponse[]> {
  const response = await http.get<ApiResult<RoleSummaryResponse[]>>('/system/roles');
  return unwrapRequiredResult(response.data);
}

export async function createRole(request: RoleCreateRequest): Promise<RoleDetailResponse> {
  const response = await http.post<ApiResult<RoleDetailResponse>>('/system/roles', request);
  return unwrapRequiredResult(response.data);
}

export async function updateRole(
  id: string,
  request: RoleUpdateRequest,
): Promise<RoleDetailResponse> {
  const response = await http.put<ApiResult<RoleDetailResponse>>(`/system/roles/${id}`, request);
  return unwrapRequiredResult(response.data);
}

export async function deleteRole(id: string): Promise<void> {
  await http.delete(`/system/roles/${id}`);
}

export async function getRoleMenus(id: string): Promise<RoleMenuResponse> {
  const response = await http.get<ApiResult<RoleMenuResponse>>(`/system/roles/${id}/menus`);
  return unwrapRequiredResult(response.data);
}

export async function assignRoleMenus(id: string, menuIds: string[]): Promise<void> {
  await http.put(`/system/roles/${id}/menus`, { menuIds });
}
