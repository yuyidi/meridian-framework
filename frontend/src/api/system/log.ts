import { unwrapRequiredResult } from '@/lib/result';
import { http } from '../http';
import type {
  ApiResult,
  LoginLogPageRequest,
  LoginLogResponse,
  OperationLogPageRequest,
  OperationLogResponse,
  PageResult,
} from './types';

export async function loadLoginLogs(
  request: LoginLogPageRequest,
): Promise<PageResult<LoginLogResponse>> {
  const response = await http.get<ApiResult<PageResult<LoginLogResponse>>>(
    '/system/login-logs',
    { params: request },
  );
  return unwrapRequiredResult(response.data);
}

export async function loadOperationLogs(
  request: OperationLogPageRequest,
): Promise<PageResult<OperationLogResponse>> {
  const response = await http.get<ApiResult<PageResult<OperationLogResponse>>>(
    '/system/operation-logs',
    { params: request },
  );
  return unwrapRequiredResult(response.data);
}
