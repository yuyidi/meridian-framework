import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createOrganization, deleteOrganization, loadOrganizations, updateOrganization } from './org';
import { http } from '../http';
import type { OrgDetailResponse, OrgTreeResponse } from './types';

vi.mock('../http', () => ({
  http: {
    get: vi.fn(),
    post: vi.fn(),
    put: vi.fn(),
    delete: vi.fn(),
  },
}));

const organization: OrgTreeResponse = {
  id: '1',
  parentId: null,
  name: 'Meridian',
  path: '/1/',
  sort: 1,
  status: 1,
  children: [],
};

const detail: OrgDetailResponse = {
  id: '2',
  parentId: '1',
  name: 'Platform',
  path: '/1/2/',
  sort: 2,
  status: 1,
  remark: null,
};

describe('organization api', () => {
  beforeEach(() => {
    vi.mocked(http.get).mockReset();
    vi.mocked(http.post).mockReset();
    vi.mocked(http.put).mockReset();
    vi.mocked(http.delete).mockReset();
  });

  it('loads and unwraps the organization tree', async () => {
    vi.mocked(http.get).mockResolvedValue({
      data: { code: 0, message: 'success', data: [organization] },
    });

    await expect(loadOrganizations()).resolves.toEqual([organization]);
    expect(http.get).toHaveBeenCalledWith('/system/orgs');
  });

  it('creates an organization', async () => {
    const request = { name: 'Platform', parentId: '1', sort: 2, status: 1, remark: null };
    vi.mocked(http.post).mockResolvedValue({
      data: { code: 0, message: 'success', data: detail },
    });

    await expect(createOrganization(request)).resolves.toEqual(detail);
    expect(http.post).toHaveBeenCalledWith('/system/orgs', request);
  });

  it('updates an organization', async () => {
    const request = { name: 'Platform Team', parentId: '1', sort: 3, status: 1, remark: 'Updated' };
    vi.mocked(http.put).mockResolvedValue({
      data: { code: 0, message: 'success', data: { ...detail, ...request } },
    });

    await expect(updateOrganization('2', request)).resolves.toMatchObject(request);
    expect(http.put).toHaveBeenCalledWith('/system/orgs/2', request);
  });

  it('deletes an organization', async () => {
    vi.mocked(http.delete).mockResolvedValue({
      data: { code: 0, message: 'success', data: null },
    });

    await expect(deleteOrganization('2')).resolves.toBeUndefined();
    expect(http.delete).toHaveBeenCalledWith('/system/orgs/2');
  });
});
