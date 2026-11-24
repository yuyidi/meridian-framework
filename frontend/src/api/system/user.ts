import { unwrapRequiredResult } from '@/lib/result';
import { http } from '../http';
import type {
  ApiResult,
  PageResult,
  UserCreateRequest,
  UserDetailResponse,
  UserPageRequest,
  UserPageResponse,
  UserRolesResponse,
  UserUpdateRequest,
} from './types';

export async function loadUsers(request: UserPageRequest): Promise<PageResult<UserPageResponse>> {
  const response = await http.get<ApiResult<PageResult<UserPageResponse>>>('/system/users', {
    params: request,
  });
  return unwrapRequiredResult(response.data);
}

export async function loadUser(id: string): Promise<UserDetailResponse> {
  const response = await http.get<ApiResult<UserDetailResponse>>(`/system/users/${id}`);
  return unwrapRequiredResult(response.data);
}

export async function createUser(request: UserCreateRequest): Promise<UserDetailResponse> {
  const response = await http.post<ApiResult<UserDetailResponse>>('/system/users', request);
  return unwrapRequiredResult(response.data);
}

export async function updateUser(
  id: string,
  request: UserUpdateRequest,
): Promise<UserDetailResponse> {
  const response = await http.put<ApiResult<UserDetailResponse>>(`/system/users/${id}`, request);
  return unwrapRequiredResult(response.data);
}

export async function changeUserStatus(id: string, status: number): Promise<void> {
  await http.patch(`/system/users/${id}/status`, { status });
}

export async function resetUserPassword(id: string, password: string): Promise<void> {
  await http.patch(`/system/users/${id}/password`, { password });
}

export async function deleteUser(id: string): Promise<void> {
  await http.delete(`/system/users/${id}`);
}

export async function getUserRoles(id: string): Promise<UserRolesResponse> {
  const response = await http.get<ApiResult<UserRolesResponse>>(`/system/users/${id}/roles`);
  return unwrapRequiredResult(response.data);
}

export async function assignUserRoles(id: string, roleIds: string[]): Promise<void> {
  await http.put(`/system/users/${id}/roles`, { roleIds });
}
