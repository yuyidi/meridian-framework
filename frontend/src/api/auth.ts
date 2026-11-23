import { unwrapRequiredResult } from '@/lib/result';
import { http } from './http';
import type { ApiResult, LoginResponse, RefreshResponse } from './types';

export async function login(username: string, password: string): Promise<LoginResponse> {
  const response = await http.post<ApiResult<LoginResponse>>('/auth/login', { username, password });
  return unwrapRequiredResult(response.data);
}

export async function refresh(): Promise<RefreshResponse> {
  const response = await http.post<ApiResult<RefreshResponse>>(
    '/auth/refresh',
    undefined,
    { headers: { 'X-Meridian-Refresh': '1' } },
  );
  return unwrapRequiredResult(response.data);
}

export async function logout(): Promise<void> {
  await http.post('/auth/logout', undefined, {
    headers: { 'X-Meridian-Refresh': '1' },
  });
}
