export interface ApiResult<T> {
  code: string | number;
  message: string;
  data: T | null;
  traceId?: string | null;
}

export function unwrapResult<T>(result: ApiResult<T>): T {
  if (result.code !== 0) {
    throw new Error(result.message || 'Request failed');
  }
  if (result.data === null || result.data === undefined) {
    throw new Error(result.message || 'Request failed');
  }

  return result.data;
}
