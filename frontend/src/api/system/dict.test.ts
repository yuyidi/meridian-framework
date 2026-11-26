import { beforeEach, describe, expect, it, vi } from 'vitest';
import {
  createDictItem,
  createDictType,
  deleteDictItem,
  deleteDictType,
  loadDictItems,
  loadDictOptions,
  loadDictTypes,
  updateDictItem,
  updateDictType,
} from './dict';
import { http } from '../http';
import type {
  DictItemOptionResponse,
  DictItemPageRequest,
  DictItemResponse,
  DictTypePageRequest,
  DictTypeResponse,
} from './types';

vi.mock('../http', () => ({
  http: {
    get: vi.fn(),
    post: vi.fn(),
    put: vi.fn(),
    delete: vi.fn(),
  },
}));

const typePageRequest: DictTypePageRequest = {
  page: 2,
  size: 10,
  keyword: 'user',
  status: 1,
};

const dictType: DictTypeResponse = {
  id: '10',
  code: 'user-status',
  name: '用户状态',
  status: 1,
  remark: 'User status options',
  itemCount: 2,
  createdAt: '2026-11-25T08:00:00',
};

const itemPageRequest: DictItemPageRequest = {
  page: 1,
  size: 20,
  keyword: '启用',
  status: 1,
};

const dictItem: DictItemResponse = {
  id: '20',
  typeId: '10',
  label: '启用',
  value: 'ENABLED',
  sort: 1,
  status: 1,
  remark: 'Enabled account',
};

const dictOptions: DictItemOptionResponse[] = [
  {
    id: '20',
    label: '启用',
    value: 'ENABLED',
    sort: 1,
  },
  {
    id: '21',
    label: '禁用',
    value: 'DISABLED',
    sort: 2,
  },
];

describe('system dict api', () => {
  beforeEach(() => {
    vi.mocked(http.get).mockReset();
    vi.mocked(http.post).mockReset();
    vi.mocked(http.put).mockReset();
    vi.mocked(http.delete).mockReset();
  });

  it('loads and unwraps dictionary type pages with filters', async () => {
    vi.mocked(http.get).mockResolvedValue({
      data: {
        code: 0,
        message: 'success',
        data: { records: [dictType], total: 1, page: 2, size: 10 },
      },
    });

    await expect(loadDictTypes(typePageRequest)).resolves.toEqual({
      records: [dictType],
      total: 1,
      page: 2,
      size: 10,
    });
    expect(http.get).toHaveBeenCalledWith('/system/dicts', {
      params: typePageRequest,
    });
  });

  it('creates a dictionary type', async () => {
    const request = {
      code: 'user-status',
      name: '用户状态',
      status: 1,
      remark: 'User status options',
    };
    vi.mocked(http.post).mockResolvedValue({
      data: { code: 0, message: 'success', data: dictType },
    });

    await expect(createDictType(request)).resolves.toEqual(dictType);
    expect(http.post).toHaveBeenCalledWith('/system/dicts', request);
  });

  it('updates a dictionary type', async () => {
    const request = {
      code: 'user-status',
      name: '用户状态',
      status: 1,
      remark: 'Updated options',
    };
    vi.mocked(http.put).mockResolvedValue({
      data: { code: 0, message: 'success', data: { ...dictType, remark: 'Updated options' } },
    });

    await expect(updateDictType('10', request)).resolves.toEqual({
      ...dictType,
      remark: 'Updated options',
    });
    expect(http.put).toHaveBeenCalledWith('/system/dicts/10', request);
  });

  it('deletes a dictionary type', async () => {
    vi.mocked(http.delete).mockResolvedValue({
      data: { code: 0, message: 'success', data: null },
    });

    await expect(deleteDictType('10')).resolves.toBeUndefined();
    expect(http.delete).toHaveBeenCalledWith('/system/dicts/10');
  });

  it('loads and unwraps dictionary item pages with filters', async () => {
    vi.mocked(http.get).mockResolvedValue({
      data: {
        code: 0,
        message: 'success',
        data: { records: [dictItem], total: 1, page: 1, size: 20 },
      },
    });

    await expect(loadDictItems('10', itemPageRequest)).resolves.toEqual({
      records: [dictItem],
      total: 1,
      page: 1,
      size: 20,
    });
    expect(http.get).toHaveBeenCalledWith('/system/dicts/10/items', {
      params: itemPageRequest,
    });
  });

  it('creates a dictionary item under its type', async () => {
    const request = {
      label: '启用',
      value: 'ENABLED',
      sort: 1,
      status: 1,
      remark: 'Enabled account',
    };
    vi.mocked(http.post).mockResolvedValue({
      data: { code: 0, message: 'success', data: dictItem },
    });

    await expect(createDictItem('10', request)).resolves.toEqual(dictItem);
    expect(http.post).toHaveBeenCalledWith('/system/dicts/10/items', request);
  });

  it('updates a dictionary item under its type', async () => {
    const request = {
      label: '已启用',
      value: 'ENABLED',
      sort: 2,
      status: 1,
      remark: 'Enabled account',
    };
    vi.mocked(http.put).mockResolvedValue({
      data: {
        code: 0,
        message: 'success',
        data: { ...dictItem, label: '已启用', sort: 2 },
      },
    });

    await expect(updateDictItem('10', '20', request)).resolves.toEqual({
      ...dictItem,
      label: '已启用',
      sort: 2,
    });
    expect(http.put).toHaveBeenCalledWith('/system/dicts/10/items/20', request);
  });

  it('deletes a dictionary item under its type', async () => {
    vi.mocked(http.delete).mockResolvedValue({
      data: { code: 0, message: 'success', data: null },
    });

    await expect(deleteDictItem('10', '20')).resolves.toBeUndefined();
    expect(http.delete).toHaveBeenCalledWith('/system/dicts/10/items/20');
  });

  it('loads and unwraps enabled options by dictionary code', async () => {
    vi.mocked(http.get).mockResolvedValue({
      data: { code: 0, message: 'success', data: dictOptions },
    });

    await expect(loadDictOptions('user-status')).resolves.toEqual(dictOptions);
    expect(http.get).toHaveBeenCalledWith('/system/dicts/by-code/user-status/items');
  });
});
