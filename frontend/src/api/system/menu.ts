import { unwrapRequiredResult } from '@/lib/result';
import { http } from '../http';
import type { ApiResult, MenuCreateRequest, MenuDetailResponse, MenuUpdateRequest } from './types';

export async function loadMenus(): Promise<MenuDetailResponse[]> {
  const response = await http.get<ApiResult<MenuDetailResponse[]>>('/system/menus');
  return unwrapRequiredResult(response.data);
}

export async function createMenu(request: MenuCreateRequest): Promise<MenuDetailResponse> {
  const response = await http.post<ApiResult<MenuDetailResponse>>('/system/menus', request);
  return unwrapRequiredResult(response.data);
}

export async function updateMenu(
  id: string,
  request: MenuUpdateRequest,
): Promise<MenuDetailResponse> {
  const response = await http.put<ApiResult<MenuDetailResponse>>(`/system/menus/${id}`, request);
  return unwrapRequiredResult(response.data);
}

export async function deleteMenu(id: string): Promise<void> {
  await http.delete(`/system/menus/${id}`);
}
