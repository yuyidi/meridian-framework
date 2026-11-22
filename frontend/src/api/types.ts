export interface HealthResponse {
  service: string;
  status: string;
}

export interface ApiResult<T> {
  code: string | number;
  message: string;
  data: T | null;
  traceId?: string | null;
}
