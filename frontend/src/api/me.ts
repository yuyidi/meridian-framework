import { unwrapRequiredResult } from '@/lib/result';
import { http } from './http';
import type { ApiResult, MenuNode, ProfileResponse } from './types';

export async function loadProfile(): Promise<ProfileResponse> {
  const response = await http.get<ApiResult<ProfileResponse>>('/me/profile');
  return unwrapRequiredResult(response.data);
}

export async function loadMenus(): Promise<MenuNode[]> {
  const response = await http.get<ApiResult<MenuNode[]>>('/me/menus');
  return unwrapRequiredResult(response.data);
}

export async function loadPermissions(): Promise<string[]> {
  const response = await http.get<ApiResult<string[]>>('/me/permissions');
  return unwrapRequiredResult(response.data);
}
