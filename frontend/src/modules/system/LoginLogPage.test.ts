import { flushPromises, mount, type VueWrapper } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import LoginLogPage from './LoginLogPage.vue';
import { usePermissionStore } from '@/stores/permission-store';
import { loadLoginLogs } from '@/api/system/log';
import type { LoginLogResponse, PageResult } from '@/api/system/types';

vi.mock('@/api/system/log', () => ({ loadLoginLogs: vi.fn() }));

const logs: LoginLogResponse[] = [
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
  {
    id: '2',
    username: 'bob',
    userId: '2',
    loginResult: 'FAILED',
    failureReason: 'bad password',
    ip: '192.168.1.10',
    userAgent: 'curl/8.0',
    loginAt: '2026-11-24T11:00:00',
  },
];

const page: PageResult<LoginLogResponse> = {
  records: logs,
  total: 25,
  page: 1,
  size: 20,
};

function mountLoginLogPage(
  permissionCodes: string[] = ['system:login-log:list'],
  roleCodes: string[] = ['SUPER_ADMIN'],
): VueWrapper {
  const pinia = createPinia();
  setActivePinia(pinia);
  usePermissionStore().setAuthorizationData([], permissionCodes, roleCodes);

  return mount(LoginLogPage, { global: { plugins: [pinia] } });
}

async function mountLoadedLoginLogPage() {
  const wrapper = mountLoginLogPage();
  await flushPromises();
  return wrapper;
}

describe('LoginLogPage', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    vi.mocked(loadLoginLogs).mockReset();
    vi.mocked(loadLoginLogs).mockResolvedValue(page);
  });

  it('renders login log rows', async () => {
    const wrapper = await mountLoadedLoginLogPage();

    expect(wrapper.text()).toContain('admin');
    expect(wrapper.text()).toContain('127.0.0.1');
    expect(wrapper.text()).toContain('bob');
    expect(wrapper.text()).toContain('bad password');
    expect(wrapper.find('[data-state="enabled"]').exists()).toBe(true);
    expect(wrapper.find('[data-state="disabled"]').exists()).toBe(true);
  });

  it('updates the request when the keyword changes', async () => {
    const wrapper = await mountLoadedLoginLogPage();
    vi.mocked(loadLoginLogs).mockClear();

    await wrapper.find('input[type="search"]').setValue('admin');
    await wrapper.find('form').trigger('submit');
    await flushPromises();

    expect(loadLoginLogs).toHaveBeenCalledWith(expect.objectContaining({ keyword: 'admin' }));
  });

  it('updates the request when the result filter changes', async () => {
    const wrapper = await mountLoadedLoginLogPage();
    vi.mocked(loadLoginLogs).mockClear();

    await wrapper.find('[data-testid="login-result-filter"]').setValue('FAILED');
    await wrapper.find('form').trigger('submit');
    await flushPromises();

    expect(loadLoginLogs).toHaveBeenCalledWith(expect.objectContaining({ result: 'FAILED' }));
  });

  it('rejects an invalid date range before calling the API', async () => {
    const wrapper = await mountLoadedLoginLogPage();
    vi.mocked(loadLoginLogs).mockClear();

    await wrapper.find('[data-testid="login-start-time"]').setValue('2026-11-30T00:00:00');
    await wrapper.find('[data-testid="login-end-time"]').setValue('2026-11-01T00:00:00');
    await wrapper.find('form').trigger('submit');
    await flushPromises();

    expect(loadLoginLogs).not.toHaveBeenCalled();
    expect(wrapper.find('[data-testid="login-log-error"]').text())
      .toContain('开始时间不能晚于结束时间');
  });

  it('moves to the next page', async () => {
    const wrapper = await mountLoadedLoginLogPage();
    vi.mocked(loadLoginLogs).mockClear();
    vi.mocked(loadLoginLogs).mockResolvedValue({ ...page, page: 2 });

    await wrapper.find('[data-testid="pagination-next"]').trigger('click');
    await flushPromises();

    expect(loadLoginLogs).toHaveBeenCalledWith(expect.objectContaining({ page: 2 }));
  });

  it('renders API errors inline', async () => {
    vi.mocked(loadLoginLogs).mockRejectedValue(new Error('login log unavailable'));
    const wrapper = mountLoginLogPage();
    await flushPromises();

    expect(wrapper.find('[data-testid="login-log-error"]').text())
      .toContain('login log unavailable');
  });

  it('remains read-only for view-only users', async () => {
    const wrapper = await mountLoadedLoginLogPage();
    expect(wrapper.find('[data-testid="login-log-error"]').exists()).toBe(false);
    expect(wrapper.find('[data-testid="pagination-next"]').exists()).toBe(true);

    wrapper.unmount();
    const viewOnly = mountLoginLogPage(['system:login-log:list'], ['USER']);
    await flushPromises();

    expect(viewOnly.text()).toContain('admin');
    expect(viewOnly.find('[data-testid="login-log-error"]').exists()).toBe(false);
  });
});
