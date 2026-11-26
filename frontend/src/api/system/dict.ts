import { unwrapRequiredResult } from '@/lib/result';
import { http } from '../http';
import type {
  ApiResult,
  DictItemCreateRequest,
  DictItemOptionResponse,
  DictItemPageRequest,
  DictItemResponse,
  DictItemUpdateRequest,
  DictTypeCreateRequest,
  DictTypePageRequest,
  DictTypeResponse,
  DictTypeUpdateRequest,
  PageResult,
} from './types';

export async function loadDictTypes(
  request: DictTypePageRequest,
): Promise<PageResult<DictTypeResponse>> {
  const response = await http.get<ApiResult<PageResult<DictTypeResponse>>>('/system/dicts', {
    params: request,
  });
  return unwrapRequiredResult(response.data);
}

export async function createDictType(
  request: DictTypeCreateRequest,
): Promise<DictTypeResponse> {
  const response = await http.post<ApiResult<DictTypeResponse>>('/system/dicts', request);
  return unwrapRequiredResult(response.data);
}

export async function updateDictType(
  id: string,
  request: DictTypeUpdateRequest,
): Promise<DictTypeResponse> {
  const response = await http.put<ApiResult<DictTypeResponse>>(`/system/dicts/${id}`, request);
  return unwrapRequiredResult(response.data);
}

export async function deleteDictType(id: string): Promise<void> {
  await http.delete(`/system/dicts/${id}`);
}

export async function loadDictItems(
  typeId: string,
  request: DictItemPageRequest,
): Promise<PageResult<DictItemResponse>> {
  const response = await http.get<ApiResult<PageResult<DictItemResponse>>>(
    `/system/dicts/${typeId}/items`,
    { params: request },
  );
  return unwrapRequiredResult(response.data);
}

export async function createDictItem(
  typeId: string,
  request: DictItemCreateRequest,
): Promise<DictItemResponse> {
  const response = await http.post<ApiResult<DictItemResponse>>(
    `/system/dicts/${typeId}/items`,
    request,
  );
  return unwrapRequiredResult(response.data);
}

export async function updateDictItem(
  typeId: string,
  itemId: string,
  request: DictItemUpdateRequest,
): Promise<DictItemResponse> {
  const response = await http.put<ApiResult<DictItemResponse>>(
    `/system/dicts/${typeId}/items/${itemId}`,
    request,
  );
  return unwrapRequiredResult(response.data);
}

export async function deleteDictItem(typeId: string, itemId: string): Promise<void> {
  await http.delete(`/system/dicts/${typeId}/items/${itemId}`);
}

export async function loadDictOptions(code: string): Promise<DictItemOptionResponse[]> {
  const response = await http.get<ApiResult<DictItemOptionResponse[]>>(
    `/system/dicts/by-code/${code}/items`,
  );
  return unwrapRequiredResult(response.data);
}
