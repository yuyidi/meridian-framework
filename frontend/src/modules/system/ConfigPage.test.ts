import { flushPromises, mount, type VueWrapper } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent } from 'vue';
import ConfigPage from './ConfigPage.vue';
import { usePermissionStore } from '@/stores/permission-store';
import { loadConfigs, updateConfigs } from '@/api/system/config';
import StateMessage from '@/components/business/StateMessage.vue';
import type { ConfigResponse } from '@/api/system/types';

vi.mock('@/api/system/config', () => ({
  loadConfigs: vi.fn(),
  updateConfigs: vi.fn(),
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
  {
    id: '3',
    configKey: 'token.access-token-ttl-seconds',
    configName: 'Access token TTL',
    configValue: '7200',
    valueType: 'number',
    description: 'Security-critical setting',
  },
];

const FormDrawerStub = defineComponent({
  props: {
    open: { type: Boolean, required: true },
    title: { type: String, required: true },
    saving: { type: Boolean, default: false },
    formTestId: { type: String, default: undefined },
  },
  emits: ['close', 'submit'],
  template: `
    <div v-if="open" data-testid="config-form-drawer">
      <p data-testid="config-form-title">{{ title }}</p>
      <form :data-testid="formTestId" @submit.prevent="$emit('submit')">
        <slot />
      </form>
    </div>
  `,
});

const ConfirmDialogStub = defineComponent({
  props: {
    open: { type: Boolean, required: true },
    title: { type: String, required: true },
    description: { type: String, default: '' },
    confirmText: { type: String, default: 'Confirm' },
    danger: { type: Boolean, default: false },
  },
  emits: ['confirm', 'cancel'],
  template: `
    <div v-if="open" data-testid="config-confirm-dialog">
      <p data-testid="config-confirm-title">{{ title }}</p>
      <button type="button" data-testid="config-confirm-accept" @click="$emit('confirm')">
        {{ confirmText }}
      </button>
    </div>
  `,
});

function mountConfigPage(
  permissionCodes: string[] = ['system:config:list', 'system:config:update'],
  roleCodes: string[] = ['SUPER_ADMIN'],
): VueWrapper {
  const pinia = createPinia();
  setActivePinia(pinia);
  usePermissionStore().setAuthorizationData([], permissionCodes, roleCodes);

  return mount(ConfigPage, {
    global: {
      plugins: [pinia],
      stubs: {
        FormDrawer: FormDrawerStub,
        ConfirmDialog: ConfirmDialogStub,
      },
    },
  });
}

async function mountLoadedConfigPage() {
  const wrapper = mountConfigPage();
  await flushPromises();
  return wrapper;
}

describe('ConfigPage', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    vi.mocked(loadConfigs).mockReset();
    vi.mocked(updateConfigs).mockReset();
    vi.mocked(loadConfigs).mockResolvedValue(configs);
  });

  it('renders the configuration list', async () => {
    const wrapper = await mountLoadedConfigPage();

    expect(wrapper.text()).toContain('站点名称');
    expect(wrapper.text()).toContain('site.name');
    expect(wrapper.text()).toContain('Meridian Framework');
    expect(wrapper.text()).toContain('默认首页');
    expect(wrapper.text()).toContain('system.default-home');
    expect(wrapper.text()).toContain('Access token TTL');
  });

  it('opens the edit drawer and updates the site name', async () => {
    const wrapper = await mountLoadedConfigPage();
    vi.mocked(updateConfigs).mockResolvedValue();
    vi.mocked(loadConfigs).mockResolvedValue(
      configs.map((config) =>
        config.configKey === 'site.name'
          ? { ...config, configValue: 'Meridian Enterprise Framework' }
          : config,
      ),
    );

    await wrapper.find('[data-testid="edit-config-1"]').trigger('click');
    await flushPromises();

    expect(wrapper.find('[data-testid="config-form-title"]').text()).toContain('编辑系统配置');
    expect(wrapper.find('[data-testid="config-key"]').text()).toContain('site.name');
    await wrapper.find('[data-testid="config-value"]').setValue('Meridian Enterprise Framework');
    await wrapper.find('[data-testid="config-form"]').trigger('submit');
    await flushPromises();

    expect(updateConfigs).toHaveBeenCalledWith([
      { configKey: 'site.name', configValue: 'Meridian Enterprise Framework' },
    ]);
    expect(loadConfigs).toHaveBeenCalledTimes(2);
    expect(wrapper.text()).toContain('Meridian Enterprise Framework');
  });

  it('renders page load errors with StateMessage', async () => {
    vi.mocked(loadConfigs).mockRejectedValue(new Error('config load failed'));
    const wrapper = mountConfigPage();

    await flushPromises();

    expect(wrapper.findComponent(StateMessage).props()).toMatchObject({
      state: 'error',
      message: 'config load failed',
    });
  });

  it('shows backend update errors inline', async () => {
    const wrapper = await mountLoadedConfigPage();
    vi.mocked(updateConfigs).mockRejectedValue(
      new Error('security-critical system configuration key is not editable'),
    );

    await wrapper.find('[data-testid="edit-config-1"]').trigger('click');
    await flushPromises();
    await wrapper.find('[data-testid="config-value"]').setValue('New Name');
    await wrapper.find('[data-testid="config-form"]').trigger('submit');
    await flushPromises();

    expect(wrapper.find('[data-testid="config-error"]').text())
      .toContain('security-critical system configuration key is not editable');
  });

  it('does not offer editing for security-critical keys', async () => {
    const wrapper = await mountLoadedConfigPage();

    expect(wrapper.find('[data-testid="edit-config-1"]').exists()).toBe(true);
    expect(wrapper.find('[data-testid="edit-config-2"]').exists()).toBe(true);
    expect(wrapper.find('[data-testid="edit-config-3"]').exists()).toBe(false);
  });

  it('hides update actions for view-only users', async () => {
    const wrapper = await mountLoadedConfigPage();
    expect(wrapper.find('[data-testid="edit-config-1"]').exists()).toBe(true);
    wrapper.unmount();

    const viewOnly = mountConfigPage(['system:config:list'], ['USER']);
    await flushPromises();

    expect(viewOnly.find('[data-testid="edit-config-1"]').exists()).toBe(false);
    expect(viewOnly.find('[data-testid="edit-config-2"]').exists()).toBe(false);
    expect(viewOnly.text()).toContain('站点名称');
  });
});
