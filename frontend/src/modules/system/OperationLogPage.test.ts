import { flushPromises, mount, type VueWrapper } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent } from 'vue';
import OperationLogPage from './OperationLogPage.vue';
import { usePermissionStore } from '@/stores/permission-store';
import { loadOperationLogs } from '@/api/system/log';
import type { OperationLogResponse, PageResult } from '@/api/system/types';

vi.mock('@/api/system/log', () => ({ loadOperationLogs: vi.fn() }));

const operationLogs: OperationLogResponse[] = [
  {
    id: '1',
    traceId: 'trace-1',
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
  {
    id: '2',
    traceId: 'trace-2',
    userId: '2',
    username: 'bob',
    module: '系统配置',
    action: '更新配置',
    method: 'PUT',
    path: '/api/system/configs',
    requestParams: '{"configs":[{"configKey":"site.name","configValue":"New"}]}',
    responseCode: 'COMMON_0002',
    errorMessage: 'security-critical system configuration key is not editable',
    costMs: 18,
    ip: '192.168.1.10',
    userAgent: 'curl/8.0',
    operationAt: '2026-11-24T11:00:00',
  },
];

const page: PageResult<OperationLogResponse> = {
  records: operationLogs,
  total: 25,
  page: 1,
  size: 20,
};


const DetailDrawerStub = defineComponent({
  props: {
    open: { type: Boolean, required: true },
    title: { type: String, required: true },
    saving: { type: Boolean, default: false },
    formTestId: { type: String, default: undefined },
  },
  emits: ['close', 'submit'],
  template: `
    <div v-if="open" data-testid="operation-detail-drawer">
      <p data-testid="operation-form-title">{{ title }}</p>
      <form :data-testid="formTestId" @submit.prevent="$emit('submit')">
        <slot />
      </form>
      <slot name="footer" />
    </div>
  `,
});

function mountOperationLogPage(
  permissionCodes: string[] = ['system:operation-log:list'],
  roleCodes: string[] = ['SUPER_ADMIN'],
): VueWrapper {
  const pinia = createPinia();
  setActivePinia(pinia);
  usePermissionStore().setAuthorizationData([], permissionCodes, roleCodes);

  return mount(OperationLogPage, {
    global: {
      plugins: [pinia],
      stubs: { DetailDrawer: DetailDrawerStub },
    },
  });
}

async function mountLoadedOperationLogPage() {
  const wrapper = mountOperationLogPage();
  await flushPromises();
  return wrapper;
}

describe('OperationLogPage', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    vi.mocked(loadOperationLogs).mockReset();
    vi.mocked(loadOperationLogs).mockResolvedValue(page);
  });

  it('renders operation log rows', async () => {
    const wrapper = await mountLoadedOperationLogPage();

    expect(wrapper.text()).toContain('admin');
    expect(wrapper.text()).toContain('用户管理');
    expect(wrapper.text()).toContain('创建用户');
    expect(wrapper.text()).toContain('POST');
    expect(wrapper.text()).toContain('/api/system/users');
    expect(wrapper.text()).toContain('系统配置');
    expect(wrapper.text()).toContain('更新配置');
  });

  it('updates the request when the keyword changes', async () => {
    const wrapper = await mountLoadedOperationLogPage();
    vi.mocked(loadOperationLogs).mockClear();

    await wrapper.find('input[type="search"]').setValue('admin');
    await wrapper.find('form').trigger('submit');
    await flushPromises();

    expect(loadOperationLogs).toHaveBeenCalledWith(expect.objectContaining({ keyword: 'admin' }));
  });

  it('updates the request when module, action, and trace filters change', async () => {
    const wrapper = await mountLoadedOperationLogPage();
    vi.mocked(loadOperationLogs).mockClear();

    await wrapper.find('[data-testid="operation-module-filter"]').setValue('系统配置');
    await wrapper.find('[data-testid="operation-action-filter"]').setValue('更新配置');
    await wrapper.find('[data-testid="operation-trace-filter"]').setValue('trace-2');
    await wrapper.find('form').trigger('submit');
    await flushPromises();

    expect(loadOperationLogs).toHaveBeenCalledWith(expect.objectContaining({
      module: '系统配置',
      action: '更新配置',
      traceId: 'trace-2',
    }));
  });

  it('rejects an invalid date range before calling the API', async () => {
    const wrapper = await mountLoadedOperationLogPage();
    vi.mocked(loadOperationLogs).mockClear();

    await wrapper.find('[data-testid="operation-start-time"]').setValue('2026-11-30T00:00:00');
    await wrapper.find('[data-testid="operation-end-time"]').setValue('2026-11-01T00:00:00');
    await wrapper.find('form').trigger('submit');
    await flushPromises();

    expect(loadOperationLogs).not.toHaveBeenCalled();
    expect(wrapper.find('[data-testid="operation-log-error"]').text())
      .toContain('开始时间不能晚于结束时间');
  });

  it('shows sanitized request parameters and error message in the detail drawer', async () => {
    const wrapper = await mountLoadedOperationLogPage();

    await wrapper.find('[data-testid="operation-detail-2"]').trigger('click');
    await flushPromises();

    expect(wrapper.find('[data-testid="operation-detail-title"]').text()).toContain('操作日志详情');
    expect(wrapper.find('[data-testid="operation-request-params"]').text()).toContain('site.name');
    expect(wrapper.find('[data-testid="operation-request-params"]').text()).toContain('New');
    expect(wrapper.find('[data-testid="operation-error-message"]').text())
      .toContain('security-critical system configuration key is not editable');
  });

  it('moves to the next page', async () => {
    const wrapper = await mountLoadedOperationLogPage();
    vi.mocked(loadOperationLogs).mockClear();
    vi.mocked(loadOperationLogs).mockResolvedValue({ ...page, page: 2 });

    await wrapper.find('[data-testid="pagination-next"]').trigger('click');
    await flushPromises();

    expect(loadOperationLogs).toHaveBeenCalledWith(expect.objectContaining({ page: 2 }));
  });

  it('renders API errors inline', async () => {
    vi.mocked(loadOperationLogs).mockRejectedValue(new Error('operation log unavailable'));
    const wrapper = mountOperationLogPage();
    await flushPromises();

    expect(wrapper.find('[data-testid="operation-log-error"]').text())
      .toContain('operation log unavailable');
  });
});
