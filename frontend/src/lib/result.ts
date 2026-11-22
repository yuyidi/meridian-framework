export interface ApiResult<T> {
  code: string | number;
  message: string;
  data: T | null;
  traceId?: string | null;
}

function assertSuccess(result: ApiResult<unknown>): void {
  if (result.code !== 0) {
    throw new Error(result.message || 'Request failed');
  }
}

export function unwrapResult<T>(result: ApiResult<T>): T | null {
  assertSuccess(result);
  return result.data ?? null;
}

export function unwrapRequiredResult<T>(result: ApiResult<T>): T {
  assertSuccess(result);
  if (result.data === null || result.data === undefined) {
    throw new Error(result.message || 'Request failed');
  }

  return result.data;
}
