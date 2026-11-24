import { beforeEach, describe, expect, it, vi } from 'vitest';
import { loadLoginLogs, loadOperationLogs } from './log';
import { http } from '../http';
import type {
  LoginLogPageRequest,
  LoginLogResponse,
  OperationLogPageRequest,
  OperationLogResponse,
} from './types';

vi.mock('../http', () => ({ http: { get: vi.fn() } }));

const loginRequest: LoginLogPageRequest = {
  page: 1,
  size: 20,
  keyword: 'admin',
  result: 'SUCCESS',
  startTime: '2026-11-01T00:00:00',
  endTime: '2026-11-30T23:59:59',
};

const loginLogs: LoginLogResponse[] = [
  {
    id: '1',
    username: 'admin',
    userId: '1',
    loginResult: 'SUCCESS',
    failureReason: null,
    ip: '127.0.0.1',
    userAgent: 'Mozilla/5.0',
    loginAt: '2026-11-24T10:00:00',
  },
];

const operationRequest: OperationLogPageRequest = {
  page: 1,
  size: 20,
  keyword: 'user',
  module: '用户管理',
  action: '创建用户',
  traceId: 'trace-id',
  startTime: '2026-11-01T00:00:00',
  endTime: '2026-11-30T23:59:59',
};

const operationLogs: OperationLogResponse[] = [
  {
    id: '1',
    traceId: 'trace-id',
    userId: '1',
    username: 'admin',
    module: '用户管理',
    action: '创建用户',
    method: 'POST',
    path: '/api/system/users',
    requestParams: '{"username":"new.user"}',
    responseCode: '0',
    errorMessage: null,
    costMs: 42,
    ip: '127.0.0.1',
    userAgent: 'Mozilla/5.0',
    operationAt: '2026-11-24T10:00:00',
  },
];

describe('system log api', () => {
  beforeEach(() => {
    vi.mocked(http.get).mockReset();
  });

  it('loads and unwraps login log pages with filters', async () => {
    vi.mocked(http.get).mockResolvedValue({
      data: {
        code: 0,
        message: 'success',
        data: { records: loginLogs, total: 1, page: 1, size: 20 },
      },
    });

    await expect(loadLoginLogs(loginRequest)).resolves.toEqual({
      records: loginLogs,
      total: 1,
      page: 1,
      size: 20,
    });
    expect(http.get).toHaveBeenCalledWith('/system/login-logs', { params: loginRequest });
  });

  it('loads and unwraps operation log pages with filters', async () => {
    vi.mocked(http.get).mockResolvedValue({
      data: {
        code: 0,
        message: 'success',
        data: { records: operationLogs, total: 1, page: 1, size: 20 },
      },
    });

    await expect(loadOperationLogs(operationRequest)).resolves.toEqual({
      records: operationLogs,
      total: 1,
      page: 1,
      size: 20,
    });
    expect(http.get).toHaveBeenCalledWith('/system/operation-logs', { params: operationRequest });
  });
});
