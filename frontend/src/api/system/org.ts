import { unwrapRequiredResult } from '@/lib/result';
import { http } from '../http';
import type { ApiResult, OrgCreateRequest, OrgDetailResponse, OrgTreeResponse, OrgUpdateRequest } from './types';

export async function loadOrganizations(): Promise<OrgTreeResponse[]> {
  const response = await http.get<ApiResult<OrgTreeResponse[]>>('/system/orgs');
  return unwrapRequiredResult(response.data);
}

export async function createOrganization(request: OrgCreateRequest): Promise<OrgDetailResponse> {
  const response = await http.post<ApiResult<OrgDetailResponse>>('/system/orgs', request);
  return unwrapRequiredResult(response.data);
}

export async function updateOrganization(
  id: string,
  request: OrgUpdateRequest,
): Promise<OrgDetailResponse> {
  const response = await http.put<ApiResult<OrgDetailResponse>>(`/system/orgs/${id}`, request);
  return unwrapRequiredResult(response.data);
}

export async function deleteOrganization(id: string): Promise<void> {
  await http.delete(`/system/orgs/${id}`);
}
