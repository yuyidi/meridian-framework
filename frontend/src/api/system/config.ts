import { unwrapRequiredResult } from '@/lib/result';
import { http } from '../http';
import type { ApiResult, ConfigResponse, ConfigUpdateItem } from './types';

export async function loadConfigs(): Promise<ConfigResponse[]> {
  const response = await http.get<ApiResult<ConfigResponse[]>>('/system/configs');
  return unwrapRequiredResult(response.data);
}

export async function updateConfigs(items: ConfigUpdateItem[]): Promise<void> {
  await http.put('/system/configs', { configs: items });
}
