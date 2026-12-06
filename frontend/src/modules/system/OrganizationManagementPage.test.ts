import { flushPromises, mount, type VueWrapper } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent } from 'vue';
import OrganizationManagementPage from './OrganizationManagementPage.vue';
import { usePermissionStore } from '@/stores/permission-store';
import {
  createOrganization,
  deleteOrganization,
  loadOrganizations,
  updateOrganization,
} from '@/api/system/org';
import type { OrgTreeResponse } from '@/api/system/types';

vi.mock('@/api/system/org', () => ({
  loadOrganizations: vi.fn(),
  createOrganization: vi.fn(),
  updateOrganization: vi.fn(),
  deleteOrganization: vi.fn(),
}));

const child: OrgTreeResponse = {
  id: '2',
  parentId: '1',
  name: '平台部',
  path: '/1/2/',
  sort: 2,
  status: 1,
  children: [{
    id: '3',
    parentId: '2',
    name: '研发组',
    path: '/1/2/3/',
    sort: 3,
    status: 1,
    children: [],
  }],
};

const organizations: OrgTreeResponse[] = [{
  id: '1',
  parentId: null,
  name: 'Meridian',
  path: '/1/',
  sort: 1,
  status: 1,
  children: [child],
}];

const FormDrawerStub = defineComponent({
  props: {
    open: { type: Boolean, required: true },
    title: { type: String, required: true },
    saving: { type: Boolean, default: false },
    formTestId: { type: String, default: undefined },
  },
  emits: ['close', 'submit'],
  template: `
    <div v-if="open" data-testid="form-drawer">
      <p data-testid="form-title">{{ title }}</p>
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
    <div v-if="open" data-testid="confirm-dialog">
      <button type="button" data-testid="confirm-accept" @click="$emit('confirm')">
        {{ confirmText }}
      </button>
    </div>
  `,
});

function mountOrganizationPage(
  permissionCodes: string[] = [
    'system:org:list',
    'system:org:create',
    'system:org:update',
    'system:org:delete',
  ],
  roles: string[] = ['SUPER_ADMIN'],
): VueWrapper {
  const pinia = createPinia();
  setActivePinia(pinia);
  usePermissionStore().setAuthorizationData([], permissionCodes, roles);

  return mount(OrganizationManagementPage, {
    global: {
      plugins: [pinia],
      stubs: {
        FormDrawer: FormDrawerStub,
        ConfirmDialog: ConfirmDialogStub,
      },
    },
  });
}

async function mountLoadedOrganizationPage() {
  const wrapper = mountOrganizationPage();
  await flushPromises();
  return wrapper;
}

describe('OrganizationManagementPage', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    vi.mocked(loadOrganizations).mockReset();
    vi.mocked(createOrganization).mockReset();
    vi.mocked(updateOrganization).mockReset();
    vi.mocked(deleteOrganization).mockReset();

    vi.mocked(loadOrganizations).mockResolvedValue(organizations);
    vi.mocked(createOrganization).mockResolvedValue({
      id: '4',
      parentId: '1',
      name: '运营部',
      path: '/1/4/',
      sort: 4,
      status: 1,
      remark: null,
    });
    vi.mocked(updateOrganization).mockResolvedValue({
      id: '2',
      parentId: '1',
      name: '平台部',
      path: '/1/2/',
      sort: 2,
      status: 1,
      remark: null,
    });
    vi.mocked(deleteOrganization).mockResolvedValue();
  });

  it('renders the organization tree and status', async () => {
    const wrapper = await mountLoadedOrganizationPage();

    expect(wrapper.find('[data-testid="org-row-1"]').text()).toContain('Meridian');
    expect(wrapper.find('[data-testid="org-row-2"]').text()).toContain('平台部');
    expect(wrapper.find('[data-testid="org-row-3"]').text()).toContain('研发组');
    expect(wrapper.find('[data-testid="org-row-2"]').attributes('data-depth')).toBe('1');
    expect(wrapper.find('[data-testid="org-row-3"]').attributes('data-depth')).toBe('2');
    expect(wrapper.find('[data-state="enabled"]').exists()).toBe(true);
  });

  it('validates name before create', async () => {
    const wrapper = await mountLoadedOrganizationPage();

    await wrapper.find('[data-testid="create-org"]').trigger('click');
    await wrapper.find('[data-testid="org-name"]').setValue(' ');
    await wrapper.find('[data-testid="org-parent"]').setValue('');
    await wrapper.find('[data-testid="org-form"]').trigger('submit');
    await flushPromises();

    expect(createOrganization).not.toHaveBeenCalled();
    expect(wrapper.find('[data-testid="org-error"]').text()).toContain('组织名称不能为空');
  });

  it('creates a root organization when no parent is selected', async () => {
    const wrapper = await mountLoadedOrganizationPage();

    await wrapper.find('[data-testid="create-org"]').trigger('click');
    await wrapper.find('[data-testid="org-name"]').setValue('外部组织');
    await wrapper.find('[data-testid="org-parent"]').setValue('');
    await wrapper.find('[data-testid="org-form"]').trigger('submit');
    await flushPromises();

    expect(createOrganization).toHaveBeenCalledWith({
      name: '外部组织',
      parentId: null,
      sort: 4,
      status: 1,
      remark: null,
    });
  });

  it('moves an organization only to a valid parent', async () => {
    const wrapper = await mountLoadedOrganizationPage();

    await wrapper.find('[data-testid="edit-org-2"]').trigger('click');
    await flushPromises();

    const parentOptions = wrapper
      .find('[data-testid="org-parent"]')
      .findAll('option')
      .map((option) => option.element.value);

    expect(parentOptions).not.toContain('2');
    expect(parentOptions).not.toContain('3');
    expect(parentOptions).toContain('1');

    await wrapper.find('[data-testid="org-name"]').setValue('平台部门');
    await wrapper.find('[data-testid="org-parent"]').setValue('1');
    await wrapper.find('[data-testid="org-form"]').trigger('submit');
    await flushPromises();

    expect(updateOrganization).toHaveBeenCalledWith('2', {
      name: '平台部门',
      parentId: '1',
      sort: 2,
      status: 1,
      remark: null,
    });
  });

  it('confirms deletion and renders backend protection errors', async () => {
    const wrapper = await mountLoadedOrganizationPage();
    vi.mocked(loadOrganizations).mockClear();

    await wrapper.find('[data-testid="delete-org-3"]').trigger('click');
    await wrapper.find('[data-testid="confirm-accept"]').trigger('click');
    await flushPromises();

    expect(deleteOrganization).toHaveBeenCalledWith('3');
    expect(loadOrganizations).toHaveBeenCalledTimes(1);

    vi.mocked(deleteOrganization).mockRejectedValueOnce(new Error('Organization has active users'));
    await wrapper.find('[data-testid="delete-org-2"]').trigger('click');
    await wrapper.find('[data-testid="confirm-accept"]').trigger('click');
    await flushPromises();

    expect(wrapper.find('[data-testid="org-error"]').text()).toContain('Organization has active users');
  });

  it('hides management actions for view-only users', async () => {
    const wrapper = await mountLoadedOrganizationPage();
    expect(wrapper.find('[data-testid="create-org"]').exists()).toBe(true);
    wrapper.unmount();

    const viewOnly = mountOrganizationPage(['system:org:list'], ['USER']);
    await flushPromises();

    expect(viewOnly.find('[data-testid="create-org"]').exists()).toBe(false);
    expect(viewOnly.find('[data-testid="edit-org-2"]').exists()).toBe(false);
    expect(viewOnly.find('[data-testid="delete-org-2"]').exists()).toBe(false);
    expect(viewOnly.text()).toContain('Meridian');
  });
});
