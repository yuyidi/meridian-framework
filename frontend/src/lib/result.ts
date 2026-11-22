export interface ApiResult<T> {
  code: string | number;
  message: string;
  data: T;
  traceId?: string | null;
}

export function unwrapResult<T>(result: ApiResult<T>): T {
  if (result.code !== 0 && result.code !== '0') {
    throw new Error(result.message || 'Request failed');
  }
  return result.data;
}
