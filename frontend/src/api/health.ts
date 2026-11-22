import { unwrapRequiredResult } from '@/lib/result';
import { http } from './http';
import type { ApiResult, HealthResponse } from './types';

export async function getHealth(): Promise<HealthResponse> {
  const response = await http.get<ApiResult<HealthResponse>>('/health');
  return unwrapRequiredResult(response.data);
}
