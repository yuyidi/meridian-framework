import { beforeEach, describe, expect, it, vi } from 'vitest';
import { loadConfigs, updateConfigs } from './config';
import { http } from '../http';
import type { ConfigResponse, ConfigUpdateItem } from './types';

vi.mock('../http', () => ({
  http: {
    get: vi.fn(),
    put: vi.fn(),
  },
}));

const configs: ConfigResponse[] = [
  {
    id: '1',
    configKey: 'site.name',
    configName: '站点名称',
    configValue: 'Meridian Framework',
    valueType: 'string',
    description: 'Default site name',
  },
  {
    id: '2',
    configKey: 'system.default-home',
    configName: '默认首页',
    configValue: '/',
    valueType: 'string',
    description: 'Default workbench route',
  },
];

describe('system config api', () => {
  beforeEach(() => {
    vi.mocked(http.get).mockReset();
    vi.mocked(http.put).mockReset();
  });

  it('loads and unwraps system configurations', async () => {
    vi.mocked(http.get).mockResolvedValue({
      data: { code: 0, message: 'success', data: configs },
    });

    await expect(loadConfigs()).resolves.toEqual(configs);
    expect(http.get).toHaveBeenCalledWith('/system/configs');
  });

  it('updates supported configurations in one request', async () => {
    const items: ConfigUpdateItem[] = [
      { configKey: 'site.name', configValue: 'Meridian Enterprise Framework' },
      { configKey: 'system.default-home', configValue: '/dashboard' },
    ];
    vi.mocked(http.put).mockResolvedValue({
      data: { code: 0, message: 'success', data: null },
    });

    await expect(updateConfigs(items)).resolves.toBeUndefined();
    expect(http.put).toHaveBeenCalledWith('/system/configs', { configs: items });
  });
});
