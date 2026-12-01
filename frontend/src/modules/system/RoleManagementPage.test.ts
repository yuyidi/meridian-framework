import { flushPromises, mount, type VueWrapper } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { afterEach, beforeEach, beforeAll, describe, expect, it, vi } from 'vitest';
import { defineComponent, nextTick } from 'vue';
import RoleManagementPage from './RoleManagementPage.vue';
import { usePermissionStore } from '@/stores/permission-store';
import {
  assignRoleMenus,
  createRole,
  deleteRole,
  getRoleMenus,
  loadRoles,
  updateRole,
} from '@/api/system/role';
import { loadMenus } from '@/api/system/menu';
import type { MenuDetailResponse, RoleSummaryResponse } from '@/api/system/types';

vi.mock('@/api/system/role', async (importOriginal) => {
  const actual = await importOriginal<typeof import('@/api/system/role')>();
  return {
    ...actual,
    loadRoles: vi.fn(),
    createRole: vi.fn(),
    updateRole: vi.fn(),
    deleteRole: vi.fn(),
    getRoleMenus: vi.fn(),
    assignRoleMenus: vi.fn(),
  };
});

vi.mock('@/api/system/menu', () => ({
  loadMenus: vi.fn(),
}));

beforeAll(() => {
  window.matchMedia ??= vi.fn().mockImplementation((query: string) => ({
    matches: false,
    media: query,
    onchange: null,
    addListener: vi.fn(),
    removeListener: vi.fn(),
    addEventListener: vi.fn(),
    removeEventListener: vi.fn(),
    dispatchEvent: vi.fn(),
  }));
});
const roles: RoleSummaryResponse[] = [
  { id: '2', name: '普通用户', code: 'USER', status: 1, dataScope: 'SELF' },
  { id: '30', name: '运营', code: 'OPERATOR', status: 1, dataScope: 'ORG_ONLY' },
];

const childMenu: MenuDetailResponse = {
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

const menus: MenuDetailResponse[] = [{
  id: '1',
  parentId: null,
  name: '工作台',
  type: 2,
  routePath: '/',
  componentKey: 'dashboard/workbench',
  permission: null,
  icon: null,
  sort: 1,
  visible: true,
  status: 1,
  remark: null,
  children: [{
    id: '100',
    parentId: '1',
    name: '系统管理',
    type: 1,
    routePath: '/system',
    componentKey: null,
    permission: null,
    icon: null,
    sort: 100,
    visible: true,
    status: 1,
    remark: null,
    children: [childMenu],
  }],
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
      <p data-testid="confirm-title">{{ title }}</p>
      <button type="button" data-testid="confirm-accept" :disabled="danger" @click="$emit('confirm')">
        {{ confirmText }}
      </button>
    </div>
  `,
});

function mountRolePage(
  permissionCodes: string[] = [
    'system:role:list',
    'system:role:create',
    'system:role:update',
    'system:role:delete',
    'system:role:assign-menu',
  ],
  roleCodes: string[] = ['SUPER_ADMIN'],
): VueWrapper {
  const pinia = createPinia();
  setActivePinia(pinia);
  usePermissionStore().setAuthorizationData([], permissionCodes, roleCodes);

  return mount(RoleManagementPage, {
    global: {
      plugins: [pinia],
      stubs: {
        FormDrawer: FormDrawerStub,
        ConfirmDialog: ConfirmDialogStub,
      },
    },
  });
}

async function mountLoadedRolePage() {
  const wrapper = mountRolePage();
  await flushPromises();
  return wrapper;
}

function selectedDataScopeLabel(wrapper: VueWrapper): string {
  const field = wrapper.find('[data-testid="role-data-scope"]');
  if (!field.exists()) {
    return '';
  }

  if (field.element instanceof HTMLSelectElement) {
    return field.element.selectedOptions[0]?.textContent?.trim() ?? '';
  }

  return field.text().trim();
}

async function openDataScopeOptions(wrapper: VueWrapper) {
  await wrapper.find('[data-testid="role-data-scope"]').trigger('click');
  await nextTick();
}

async function selectDataScope(wrapper: VueWrapper, value: string) {
  await openDataScopeOptions(wrapper);
  const option = document.querySelector(`[data-testid="data-scope-option-${value}"]`);
  expect(option).not.toBeNull();
  option?.dispatchEvent(new Event('click', { bubbles: true }));
  await nextTick();
  await flushPromises();
}

describe('RoleManagementPage', () => {
  afterEach(() => {
    document.body.innerHTML = '';
  });

  beforeEach(() => {
    setActivePinia(createPinia());
    vi.mocked(loadRoles).mockReset();
    vi.mocked(createRole).mockReset();
    vi.mocked(updateRole).mockReset();
    vi.mocked(deleteRole).mockReset();
    vi.mocked(getRoleMenus).mockReset();
    vi.mocked(assignRoleMenus).mockReset();
    vi.mocked(loadMenus).mockReset();

    vi.mocked(loadRoles).mockResolvedValue(roles);
    vi.mocked(loadMenus).mockResolvedValue(menus);
    vi.mocked(getRoleMenus).mockResolvedValue({ roleId: '30', menuIds: ['1'] });
  });

  it('renders the role list', async () => {
    const wrapper = await mountLoadedRolePage();

    expect(wrapper.text()).toContain('普通用户');
    expect(wrapper.text()).toContain('USER');
    expect(wrapper.text()).toContain('运营');
    expect(wrapper.find('[data-state="enabled"]').exists()).toBe(true);
  });

  it('displays data scope labels in the role list', async () => {
    const wrapper = await mountLoadedRolePage();

    expect(wrapper.text()).toContain('仅本人数据');
    expect(wrapper.text()).toContain('仅本组织');
  });

  it('defaults the create form to SELF data scope', async () => {
    const wrapper = await mountLoadedRolePage();

    await wrapper.find('[data-testid="create-role"]').trigger('click');

    expect(selectedDataScopeLabel(wrapper)).toBe('仅本人数据');
  });

  it('sends the selected data scope when creating a role', async () => {
    const wrapper = await mountLoadedRolePage();
    vi.mocked(createRole).mockResolvedValue({
      id: '31',
      name: '区域管理员',
      code: 'REGION_ADMIN',
      description: null,
      status: 1,
      dataScope: 'ALL',
      createdAt: null,
    });

    await wrapper.find('[data-testid="create-role"]').trigger('click');
    await wrapper.find('[data-testid="role-name"]').setValue('区域管理员');
    await wrapper.find('[data-testid="role-code"]').setValue('REGION_ADMIN');
    await selectDataScope(wrapper, 'ALL');
    await wrapper.find('[data-testid="role-form"]').trigger('submit');
    await flushPromises();

    expect(createRole).toHaveBeenCalledWith({
      name: '区域管理员',
      code: 'REGION_ADMIN',
      description: null,
      status: 1,
      dataScope: 'ALL',
    });
  });

  it('loads the existing data scope when editing a role', async () => {
    const wrapper = await mountLoadedRolePage();

    await wrapper.find('[data-testid="edit-role-30"]').trigger('click');

    expect(selectedDataScopeLabel(wrapper)).toBe('仅本组织');
  });

  it('sends the selected data scope when updating a role', async () => {
    const wrapper = await mountLoadedRolePage();
    vi.mocked(updateRole).mockResolvedValue({
      id: '30',
      name: '运营团队',
      code: 'OPERATOR',
      description: null,
      status: 1,
      dataScope: 'ORG_AND_CHILDREN',
      createdAt: null,
    });

    await wrapper.find('[data-testid="edit-role-30"]').trigger('click');
    await wrapper.find('[data-testid="role-name"]').setValue('运营团队');
    await selectDataScope(wrapper, 'ORG_AND_CHILDREN');
    await wrapper.find('[data-testid="role-form"]').trigger('submit');
    await flushPromises();

    expect(updateRole).toHaveBeenCalledWith('30', {
      name: '运营团队',
      description: null,
      status: 1,
      dataScope: 'ORG_AND_CHILDREN',
    });
  });

  it('renders only the four approved data scope options', async () => {
    const wrapper = await mountLoadedRolePage();

    await wrapper.find('[data-testid="create-role"]').trigger('click');
    await openDataScopeOptions(wrapper);

    const optionValues = Array.from(
      document.querySelectorAll('[data-testid^="data-scope-option-"]'),
    ).map((option) => option.getAttribute('data-testid')?.replace('data-scope-option-', ''));
    expect(optionValues).toEqual(['ALL', 'ORG_AND_CHILDREN', 'ORG_ONLY', 'SELF']);
    expect(document.body.textContent).not.toContain('CUSTOM_ORG');
  });

  it('validates role code format before create', async () => {
    const wrapper = await mountLoadedRolePage();

    await wrapper.find('[data-testid="create-role"]').trigger('click');
    await wrapper.find('[data-testid="role-name"]').setValue('运营');
    await wrapper.find('[data-testid="role-code"]').setValue('operator');
    await wrapper.find('[data-testid="role-form"]').trigger('submit');
    await flushPromises();

    expect(createRole).not.toHaveBeenCalled();
    expect(wrapper.find('[data-testid="role-error"]').text())
      .toContain('角色编码必须以大写字母开头');
  });

  it('creates and updates roles while keeping code immutable on update', async () => {
    const wrapper = await mountLoadedRolePage();
    vi.mocked(createRole).mockResolvedValue({
      id: '30',
      name: '运营',
      code: 'OPERATOR',
      description: null,
      status: 1,
      dataScope: 'ALL',
      createdAt: null,
    });

    await wrapper.find('[data-testid="create-role"]').trigger('click');
    await wrapper.find('[data-testid="role-name"]').setValue('运营');
    await wrapper.find('[data-testid="role-code"]').setValue('OPERATOR');
    await wrapper.find('[data-testid="role-form"]').trigger('submit');
    await flushPromises();

    expect(createRole).toHaveBeenCalledWith({
      name: '运营',
      code: 'OPERATOR',
      description: null,
      status: 1,
      dataScope: 'SELF',
    });

    vi.mocked(updateRole).mockResolvedValue({
      id: '30',
      name: '运营团队',
      code: 'OPERATOR',
      description: 'Updated',
      status: 1,
      dataScope: 'ORG_AND_CHILDREN',
      createdAt: null,
    });
    await wrapper.find('[data-testid="edit-role-30"]').trigger('click');
    await flushPromises();

    expect(wrapper.find('[data-testid="role-code"]').exists()).toBe(false);
    await wrapper.find('[data-testid="role-name"]').setValue('运营团队');
    await wrapper.find('[data-testid="role-description"]').setValue('Updated');
    await wrapper.find('[data-testid="role-form"]').trigger('submit');
    await flushPromises();

    expect(updateRole).toHaveBeenCalledWith('30', {
      name: '运营团队',
      description: 'Updated',
      status: 1,
      dataScope: 'ORG_ONLY',
    });
  });

  it('adds ancestor menus when selecting a child menu', async () => {
    const wrapper = await mountLoadedRolePage();

    await wrapper.find('[data-testid="menus-role-30"]').trigger('click');
    await flushPromises();

    const child = wrapper.find('[data-testid="menu-checkbox-101"]');
    await child.setValue(true);
    await flushPromises();

    expect((wrapper.find('[data-testid="menu-checkbox-1"]').element as HTMLInputElement).checked).toBe(true);
    expect((wrapper.find('[data-testid="menu-checkbox-100"]').element as HTMLInputElement).checked).toBe(true);
  });

  it('submits normalized selected menu IDs', async () => {
    const wrapper = await mountLoadedRolePage();
    vi.mocked(assignRoleMenus).mockResolvedValue();

    await wrapper.find('[data-testid="menus-role-30"]').trigger('click');
    await flushPromises();

    await wrapper.find('[data-testid="menu-checkbox-101"]').setValue(true);
    await wrapper.find('[data-testid="menu-checkbox-1"]').setValue(false);
    await wrapper.find('[data-testid="menu-checkbox-100"]').setValue(true);
    await wrapper.find('[data-testid="role-menu-form"]').trigger('submit');
    await flushPromises();

    expect(assignRoleMenus).toHaveBeenCalledWith('30', ['100', '101']);
  });

  it('blocks delete confirmation for built-in roles', async () => {
    const wrapper = await mountLoadedRolePage();

    const builtInDelete = wrapper.find('[data-testid="delete-role-2"]');
    expect(builtInDelete.attributes('disabled')).toBeDefined();

    const customDelete = wrapper.find('[data-testid="delete-role-30"]');
    expect(customDelete.attributes('disabled')).toBeUndefined();
  });

  it('hides management actions for view-only users', async () => {
    const wrapper = await mountLoadedRolePage();

    expect(wrapper.find('[data-testid="create-role"]').exists()).toBe(true);
    expect(wrapper.find('[data-testid="edit-role-30"]').exists()).toBe(true);
    wrapper.unmount();

    const viewOnly = mountRolePage(['system:role:list'], ['USER']);
    await flushPromises();

    expect(viewOnly.find('[data-testid="create-role"]').exists()).toBe(false);
    expect(viewOnly.find('[data-testid="edit-role-30"]').exists()).toBe(false);
    expect(viewOnly.find('[data-testid="menus-role-30"]').exists()).toBe(false);
    expect(viewOnly.text()).toContain('普通用户');
  });
});
