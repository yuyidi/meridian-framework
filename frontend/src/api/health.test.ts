import { describe, expect, it, vi } from 'vitest';
import { getHealth } from './health';
import { http } from './http';

vi.mock('./http', () => ({ http: { get: vi.fn() } }));

describe('getHealth', () => {
  it('requests and unwraps health response', async () => {
    vi.mocked(http.get).mockResolvedValue({
      data: { code: 0, message: 'success', data: { service: 'meridian-framework', status: 'UP' } },
    });
    await expect(getHealth()).resolves.toEqual({ service: 'meridian-framework', status: 'UP' });
    expect(http.get).toHaveBeenCalledWith('/health');
  });
});
