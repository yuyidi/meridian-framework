import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createMenu, deleteMenu, loadMenus, updateMenu } from './menu';
import { http } from '../http';
import type { MenuDetailResponse } from './types';

vi.mock('../http', () => ({
  http: {
    get: vi.fn(),
    post: vi.fn(),
    put: vi.fn(),
    delete: vi.fn(),
  },
}));

const menu: MenuDetailResponse = {
  id: '101',
  parentId: '100',
  name: '用户管理',
  type: 2,
  routePath: '/system/users',
  componentKey: 'system/users/index',
  permission: 'system:user:list',
  icon: null,
  sort: 101,
  visible: true,
  status: 1,
  remark: null,
  children: [],
};

describe('menu api', () => {
  beforeEach(() => {
    vi.mocked(http.get).mockReset();
    vi.mocked(http.post).mockReset();
    vi.mocked(http.put).mockReset();
    vi.mocked(http.delete).mockReset();
  });

  it('loads and unwraps the management menu tree', async () => {
    vi.mocked(http.get).mockResolvedValue({
      data: { code: 0, message: 'success', data: [menu] },
    });

    await expect(loadMenus()).resolves.toEqual([menu]);
    expect(http.get).toHaveBeenCalledWith('/system/menus');
  });

  it('creates a menu', async () => {
    const request = {
      name: '用户管理',
      type: 2,
      parentId: '100',
      routePath: '/system/users',
      componentKey: 'system/users/index',
      permission: 'system:user:list',
      icon: null,
      sort: 101,
      visible: true,
      status: 1,
      remark: null,
    };
    vi.mocked(http.post).mockResolvedValue({
      data: { code: 0, message: 'success', data: menu },
    });

    await expect(createMenu(request)).resolves.toEqual(menu);
    expect(http.post).toHaveBeenCalledWith('/system/menus', request);
  });

  it('updates a menu', async () => {
    const request = { ...menu, name: '账号管理' };
    vi.mocked(http.put).mockResolvedValue({
      data: { code: 0, message: 'success', data: request },
    });

    await expect(updateMenu('101', request)).resolves.toEqual(request);
    expect(http.put).toHaveBeenCalledWith('/system/menus/101', request);
  });

  it('deletes a menu', async () => {
    vi.mocked(http.delete).mockResolvedValue({
      data: { code: 0, message: 'success', data: null },
    });

    await expect(deleteMenu('101')).resolves.toBeUndefined();
    expect(http.delete).toHaveBeenCalledWith('/system/menus/101');
  });
});
