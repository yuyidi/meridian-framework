import { flushPromises, mount, type VueWrapper } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent } from 'vue';
import MenuManagementPage from './MenuManagementPage.vue';
import { usePermissionStore } from '@/stores/permission-store';
import { createMenu, deleteMenu, loadMenus, updateMenu } from '@/api/system/menu';
import type { MenuDetailResponse } from '@/api/system/types';

vi.mock('@/api/system/menu', () => ({
  loadMenus: vi.fn(),
  createMenu: vi.fn(),
  updateMenu: vi.fn(),
  deleteMenu: vi.fn(),
}));

const buttonMenu: MenuDetailResponse = {
  id: '110',
  parentId: '101',
  name: '创建用户',
  type: 3,
  routePath: null,
  componentKey: null,
  permission: 'system:user:create',
  icon: null,
  sort: 110,
  visible: true,
  status: 1,
  remark: null,
  children: [],
};

const pageMenu: MenuDetailResponse = {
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
  children: [buttonMenu],
};

const directoryMenu: MenuDetailResponse = {
  id: '100',
  parentId: null,
  name: '系统管理',
  type: 1,
  routePath: null,
  componentKey: null,
  permission: null,
  icon: null,
  sort: 100,
  visible: true,
  status: 1,
  remark: null,
  children: [pageMenu],
};

const menus: MenuDetailResponse[] = [directoryMenu];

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

function mountMenuPage(
  permissionCodes: string[] = [
    'system:menu:list',
    'system:menu:create',
    'system:menu:update',
    'system:menu:delete',
  ],
  roles: string[] = ['SUPER_ADMIN'],
): VueWrapper {
  const pinia = createPinia();
  setActivePinia(pinia);
  usePermissionStore().setAuthorizationData([], permissionCodes, roles);

  return mount(MenuManagementPage, {
    global: {
      plugins: [pinia],
      stubs: {
        FormDrawer: FormDrawerStub,
        ConfirmDialog: ConfirmDialogStub,
      },
    },
  });
}

async function mountLoadedMenuPage() {
  const wrapper = mountMenuPage();
  await flushPromises();
  return wrapper;
}

async function openCreateForm(wrapper: VueWrapper, type: number) {
  await wrapper.find('[data-testid="create-menu"]').trigger('click');
  await wrapper.find('[data-testid="menu-type"]').setValue(type);
  await wrapper.find('[data-testid="menu-name"]').setValue('自定义菜单');
}

describe('MenuManagementPage', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    vi.mocked(loadMenus).mockReset();
    vi.mocked(createMenu).mockReset();
    vi.mocked(updateMenu).mockReset();
    vi.mocked(deleteMenu).mockReset();
    vi.mocked(loadMenus).mockResolvedValue(menus);
    vi.mocked(createMenu).mockResolvedValue(pageMenu);
    vi.mocked(updateMenu).mockResolvedValue(pageMenu);
    vi.mocked(deleteMenu).mockResolvedValue();
  });

  it('renders an indented tree with type labels', async () => {
    const wrapper = await mountLoadedMenuPage();

    expect(wrapper.find('[data-testid="menu-row-100"]').text()).toContain('系统管理');
    expect(wrapper.find('[data-testid="menu-row-100"]').text()).toContain('目录');
    expect(wrapper.find('[data-testid="menu-row-101"]').text()).toContain('用户管理');
    expect(wrapper.find('[data-testid="menu-row-101"]').text()).toContain('菜单');
    expect(wrapper.find('[data-testid="menu-row-110"]').text()).toContain('创建用户');
    expect(wrapper.find('[data-testid="menu-row-110"]').text()).toContain('按钮');
    expect(wrapper.find('[data-testid="menu-row-101"]').attributes('data-depth')).toBe('1');
    expect(wrapper.find('[data-testid="menu-row-110"]').attributes('data-depth')).toBe('2');
  });

  it('requires route and component fields for type 2', async () => {
    const wrapper = await mountLoadedMenuPage();
    await openCreateForm(wrapper, 2);
    await wrapper.find('[data-testid="menu-form"]').trigger('submit');
    await flushPromises();

    expect(createMenu).not.toHaveBeenCalled();
    expect(wrapper.find('[data-testid="menu-error"]').text()).toContain('路由和组件标识不能为空');
  });

  it('requires permission and hides route/component fields for type 3', async () => {
    const wrapper = await mountLoadedMenuPage();
    await openCreateForm(wrapper, 3);

    expect(wrapper.find('[data-testid="menu-route"]').exists()).toBe(false);
    expect(wrapper.find('[data-testid="menu-component"]').exists()).toBe(false);
    expect(wrapper.find('[data-testid="menu-permission"]').exists()).toBe(true);

    await wrapper.find('[data-testid="menu-form"]').trigger('submit');
    await flushPromises();

    expect(createMenu).not.toHaveBeenCalled();
    expect(wrapper.find('[data-testid="menu-error"]').text()).toContain('权限编码不能为空');
  });

  it('hides route, component, and permission fields for type 1', async () => {
    const wrapper = await mountLoadedMenuPage();
    await openCreateForm(wrapper, 1);

    expect(wrapper.find('[data-testid="menu-route"]').exists()).toBe(false);
    expect(wrapper.find('[data-testid="menu-component"]').exists()).toBe(false);
    expect(wrapper.find('[data-testid="menu-permission"]').exists()).toBe(false);

    await wrapper.find('[data-testid="menu-form"]').trigger('submit');
    await flushPromises();

    expect(createMenu).toHaveBeenCalledWith(expect.objectContaining({
      name: '自定义菜单',
      type: 1,
      parentId: null,
      routePath: null,
      componentKey: null,
      permission: null,
    }));
  });

  it('updates a menu while preserving id and parent constraints', async () => {
    const wrapper = await mountLoadedMenuPage();

    await wrapper.find('[data-testid="edit-menu-101"]').trigger('click');
    await wrapper.find('[data-testid="menu-name"]').setValue('账号管理');
    await wrapper.find('[data-testid="menu-parent"]').setValue('100');
    await wrapper.find('[data-testid="menu-form"]').trigger('submit');
    await flushPromises();

    expect(updateMenu).toHaveBeenCalledWith('101', expect.objectContaining({
      name: '账号管理',
      parentId: '100',
      type: 2,
      routePath: '/system/users',
      componentKey: 'system/users/index',
      permission: 'system:user:list',
    }));
  });

  it('confirms deletion and refreshes the menu tree', async () => {
    const wrapper = await mountLoadedMenuPage();
    vi.mocked(loadMenus).mockClear();

    await wrapper.find('[data-testid="delete-menu-110"]').trigger('click');
    await wrapper.find('[data-testid="confirm-accept"]').trigger('click');
    await flushPromises();

    expect(deleteMenu).toHaveBeenCalledWith('110');
    expect(loadMenus).toHaveBeenCalledTimes(1);
  });

  it('renders assigned-menu deletion errors inline', async () => {
    const wrapper = await mountLoadedMenuPage();
    vi.mocked(deleteMenu).mockRejectedValueOnce(new Error('Menu has role assignments'));

    await wrapper.find('[data-testid="delete-menu-101"]').trigger('click');
    await wrapper.find('[data-testid="confirm-accept"]').trigger('click');
    await flushPromises();

    expect(wrapper.find('[data-testid="menu-error"]').text())
      .toContain('Menu has role assignments');
  });

  it('hides management actions for view-only users', async () => {
    const wrapper = await mountLoadedMenuPage();
    expect(wrapper.find('[data-testid="create-menu"]').exists()).toBe(true);
    wrapper.unmount();

    const viewOnly = mountMenuPage(['system:menu:list'], ['USER']);
    await flushPromises();

    expect(viewOnly.find('[data-testid="create-menu"]').exists()).toBe(false);
    expect(viewOnly.find('[data-testid="edit-menu-101"]').exists()).toBe(false);
    expect(viewOnly.find('[data-testid="delete-menu-101"]').exists()).toBe(false);
    expect(viewOnly.text()).toContain('系统管理');
  });
});
