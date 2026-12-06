import { flushPromises, mount, type VueWrapper } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { defineComponent } from 'vue';
import UserManagementPage from './UserManagementPage.vue';
import { usePermissionStore } from '@/stores/permission-store';
import {
  assignUserRoles,
  changeUserStatus,
  createUser,
  deleteUser,
  getUserRoles,
  loadUser,
  loadUsers,
  resetUserPassword,
  updateUser,
} from '@/api/system/user';
import { loadRoles } from '@/api/system/role';
import { loadOrganizations } from '@/api/system/org';
import type { UserDetailResponse, UserPageResponse } from '@/api/system/types';

vi.mock('@/api/system/user', () => ({
  loadUsers: vi.fn(),
  loadUser: vi.fn(),
  createUser: vi.fn(),
  updateUser: vi.fn(),
  changeUserStatus: vi.fn(),
  resetUserPassword: vi.fn(),
  deleteUser: vi.fn(),
  getUserRoles: vi.fn(),
  assignUserRoles: vi.fn(),
}));

vi.mock('@/api/system/role', () => ({
  loadRoles: vi.fn(),
}));

vi.mock('@/api/system/org', () => ({
  loadOrganizations: vi.fn(),
}));

const pageUser: UserPageResponse = {
  id: '10',
  username: 'new.user',
  nickname: 'New User',
  email: 'n***@example.com',
  phone: '138****5678',
  orgId: '1',
  status: 1,
  createdAt: '2026-11-24T00:00:00',
};

const detail: UserDetailResponse = {
  id: '10',
  username: 'new.user',
  nickname: 'New User',
  email: 'n***@example.com',
  phone: '138****5678',
  orgId: '1',
  orgName: 'Meridian',
  status: 1,
  roleIds: ['2'],
  roleNames: ['USER'],
  lastLoginAt: null,
  createdAt: '2026-11-24T00:00:00',
  remark: null,
};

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
      <button type="button" data-testid="confirm-accept" @click="$emit('confirm')">
        {{ confirmText }}
      </button>
    </div>
  `,
});

function grantFullPermissions() {
  const permissions = usePermissionStore();
  permissions.setAuthorizationData([], [
    'system:user:list',
    'system:user:create',
    'system:user:update',
    'system:user:delete',
    'system:user:assign-role',
    'system:user:reset-password',
  ], ['SUPER_ADMIN']);
}

function mountPage(permissionCodes: string[] = [
  'system:user:list',
  'system:user:create',
  'system:user:update',
  'system:user:delete',
  'system:user:assign-role',
  'system:user:reset-password',
], roles: string[] = ['SUPER_ADMIN']): VueWrapper {
  const pinia = createPinia();
  setActivePinia(pinia);
  usePermissionStore().setAuthorizationData([], permissionCodes, roles);

  return mount(UserManagementPage, {
    global: {
      plugins: [pinia],
      stubs: {
        FormDrawer: FormDrawerStub,
        ConfirmDialog: ConfirmDialogStub,
      },
    },
  });
}

async function mountLoadedPage() {
  const wrapper = mountPage();
  await flushPromises();
  return wrapper;
}

describe('UserManagementPage', () => {
  beforeEach(() => {
    setActivePinia(createPinia());

    vi.mocked(loadUsers).mockReset();
    vi.mocked(loadUser).mockReset();
    vi.mocked(createUser).mockReset();
    vi.mocked(updateUser).mockReset();
    vi.mocked(changeUserStatus).mockReset();
    vi.mocked(resetUserPassword).mockReset();
    vi.mocked(deleteUser).mockReset();
    vi.mocked(getUserRoles).mockReset();
    vi.mocked(assignUserRoles).mockReset();
    vi.mocked(loadRoles).mockReset();
    vi.mocked(loadOrganizations).mockReset();

    vi.mocked(loadUsers).mockResolvedValue({
      records: [pageUser],
      total: 1,
      page: 1,
      size: 20,
    });
    vi.mocked(loadRoles).mockResolvedValue([
      { id: '1', name: '超级管理员', code: 'SUPER_ADMIN', status: 1, dataScope: 'ALL' },
      { id: '2', name: '普通用户', code: 'USER', status: 1, dataScope: 'SELF' },
    ]);
    vi.mocked(loadOrganizations).mockResolvedValue([{
      id: '1',
      parentId: null,
      name: 'Meridian',
      path: '/1/',
      sort: 1,
      status: 1,
      children: [],
    }]);
    vi.mocked(loadUser).mockResolvedValue(detail);
    vi.mocked(getUserRoles).mockResolvedValue({ userId: '10', roleIds: ['2'] });
  });

  it('renders masked users in the data table', async () => {
    const wrapper = await mountLoadedPage();

    expect(wrapper.text()).toContain('new.user');
    expect(wrapper.text()).toContain('New User');
    expect(wrapper.text()).toContain('n***@example.com');
    expect(wrapper.text()).toContain('138****5678');
    expect(wrapper.find('[data-state="enabled"]').exists()).toBe(true);
  });

  it('updates the page request when searching', async () => {
    const wrapper = await mountLoadedPage();
    vi.mocked(loadUsers).mockClear();

    const search = wrapper.find('input[type="search"]');
    await search.setValue('new');
    await search.trigger('input');
    await wrapper.find('form[role="search"]').trigger('submit');

    expect(loadUsers).toHaveBeenCalledWith({ page: 1, size: 20, keyword: 'new' });
  });

  it('includes child organizations in the create form organization selector', async () => {
    vi.mocked(loadOrganizations).mockResolvedValue([{
      id: '1',
      parentId: null,
      name: 'Meridian',
      path: '/1/',
      sort: 1,
      status: 1,
      children: [{
        id: '2',
        parentId: '1',
        name: '华东分部',
        path: '/1/2/',
        sort: 2,
        status: 1,
        children: [],
      }],
    }]);

    const wrapper = await mountLoadedPage();
    await wrapper.find('[data-testid="create-user"]').trigger('click');
    await flushPromises();

    const options = wrapper.find('[data-testid="user-org"]').findAll('option');
    expect(options.map((option) => option.element.value)).toEqual(['', '1', '2']);
    expect(options.map((option) => option.text())).toEqual(['请选择组织', 'Meridian', '华东分部']);
  });

  it('submits a valid create request and refreshes the list', async () => {
    const wrapper = await mountLoadedPage();
    vi.mocked(createUser).mockResolvedValue(detail);
    vi.mocked(loadUsers).mockClear();

    await wrapper.find('[data-testid="create-user"]').trigger('click');
    await flushPromises();

    await wrapper.find('[data-testid="user-username"]').setValue('created.user');
    await wrapper.find('[data-testid="user-nickname"]').setValue('Created User');
    await wrapper.find('[data-testid="user-password"]').setValue('strong-password');
    await wrapper.find('[data-testid="user-email"]').setValue('created@example.com');
    await wrapper.find('[data-testid="user-phone"]').setValue('13800005678');
    await wrapper.find('[data-testid="user-org"]').setValue('1');
    await wrapper.find('[data-testid="user-role-select"]').setValue(['2']);
    await wrapper.find('[data-testid="user-form"]').trigger('submit');

    await flushPromises();
    expect(createUser).toHaveBeenCalledWith({
      username: 'created.user',
      nickname: 'Created User',
      password: 'strong-password',
      email: 'created@example.com',
      phone: '13800005678',
      orgId: '1',
      roleIds: ['2'],
      status: 1,
      remark: null,
    });
    expect(loadUsers).toHaveBeenCalledTimes(1);
  });

  it('edits a user without username or password fields', async () => {
    const wrapper = await mountLoadedPage();
    vi.mocked(updateUser).mockResolvedValue(detail);

    await wrapper.find('[data-testid="edit-user-10"]').trigger('click');
    await flushPromises();

    expect(wrapper.find('[data-testid="user-username"]').exists()).toBe(false);
    expect(wrapper.find('[data-testid="user-password"]').exists()).toBe(false);
    expect(wrapper.find('[data-testid="user-nickname"]').element).toBeDefined();

    await wrapper.find('[data-testid="user-nickname"]').setValue('Updated User');
    await wrapper.find('[data-testid="user-role-select"]').setValue(['2']);
    await wrapper.find('[data-testid="user-form"]').trigger('submit');
    await flushPromises();

    expect(updateUser).toHaveBeenCalledWith('10', {
      nickname: 'Updated User',
      email: 'n***@example.com',
      phone: '138****5678',
      orgId: '1',
      roleIds: ['2'],
      remark: null,
    });
  });

  it('assigns multiple roles through the role drawer', async () => {
    const wrapper = await mountLoadedPage();
    vi.mocked(assignUserRoles).mockResolvedValue();

    await wrapper.find('[data-testid="roles-user-10"]').trigger('click');
    await flushPromises();

    const roleSelect = wrapper.find('[data-testid="user-role-select"]');
    await roleSelect.setValue(['1', '2']);
    await wrapper.find('[data-testid="user-role-form"]').trigger('submit');
    await flushPromises();

    expect(assignUserRoles).toHaveBeenCalledWith('10', ['1', '2']);
  });


  it('opens the status confirmation dialog when the status action is clicked', async () => {
    const wrapper = await mountLoadedPage();

    await wrapper.find('[data-testid="status-user-10"]').trigger('click');
    await flushPromises();

    expect(wrapper.findComponent(ConfirmDialogStub).props('open')).toBe(true);
    expect(wrapper.find('[data-testid="confirm-dialog"]').exists()).toBe(true);
  });

  it('confirms before changing user status', async () => {
    const wrapper = await mountLoadedPage();
    vi.mocked(changeUserStatus).mockResolvedValue();

    await wrapper.find('[data-testid="status-user-10"]').trigger('click');
    await wrapper.find('[data-testid="confirm-accept"]').trigger('click');
    await flushPromises();

    expect(changeUserStatus).toHaveBeenCalledWith('10', 0);
  });

  it('validates reset-password strength before submitting', async () => {
    const wrapper = await mountLoadedPage();
    vi.mocked(resetUserPassword).mockResolvedValue();

    await wrapper.find('[data-testid="reset-user-10"]').trigger('click');
    await wrapper.find('[data-testid="reset-password-input"]').setValue('short');
    await wrapper.find('[data-testid="reset-password-form"]').trigger('submit');
    await flushPromises();

    expect(resetUserPassword).not.toHaveBeenCalled();
    expect(wrapper.find('[data-testid="page-error"]').text()).toContain('至少 8 个字符');

    await wrapper.find('[data-testid="reset-password-input"]').setValue('strong-password');
    await wrapper.find('[data-testid="reset-password-form"]').trigger('submit');
    await flushPromises();

    expect(resetUserPassword).toHaveBeenCalledWith('10', 'strong-password');
  });

  it('confirms and refreshes after deleting a user', async () => {
    const wrapper = await mountLoadedPage();
    vi.mocked(deleteUser).mockResolvedValue();
    vi.mocked(loadUsers).mockClear();

    await wrapper.find('[data-testid="delete-user-10"]').trigger('click');
    await wrapper.find('[data-testid="confirm-accept"]').trigger('click');
    await flushPromises();

    expect(deleteUser).toHaveBeenCalledWith('10');
    expect(loadUsers).toHaveBeenCalledTimes(1);
  });

  it('renders API errors inline without browser alerts', async () => {
    const alertSpy = vi.spyOn(window, 'alert').mockImplementation(() => undefined);
    vi.mocked(loadUsers).mockRejectedValueOnce(new Error('Unable to load users'));

    const wrapper = mountPage();
    await flushPromises();

    expect(wrapper.find('[data-testid="page-error"]').text()).toContain('Unable to load users');
    expect(alertSpy).not.toHaveBeenCalled();
    alertSpy.mockRestore();
  });

  it('hides create action when role assignment permission is missing', async () => {
    const wrapper = await mountLoadedPage();

    expect(wrapper.find('[data-testid="create-user"]').exists()).toBe(true);
    wrapper.unmount();

    const withoutAssignRole = mountPage([
      'system:user:list',
      'system:user:create',
      'system:user:update',
    ], ['USER']);
    await flushPromises();

    expect(withoutAssignRole.find('[data-testid="create-user"]').exists()).toBe(false);
  });

  it('does not load roles when role assignment permission is missing', async () => {
    vi.mocked(loadRoles).mockClear();
    mountPage([
      'system:user:list',
      'system:user:update',
    ], ['USER']);
    await flushPromises();

    expect(loadRoles).not.toHaveBeenCalled();
  });

  it('disables role selection when role assignment permission is missing', async () => {
    const wrapper = await mountLoadedPage();
    grantFullPermissions();

    await wrapper.find('[data-testid="edit-user-10"]').trigger('click');
    await flushPromises();
    wrapper.unmount();

    const withoutAssignRole = mountPage([
      'system:user:list',
      'system:user:update',
    ], ['USER']);
    await flushPromises();

    await withoutAssignRole.find('[data-testid="edit-user-10"]').trigger('click');
    await flushPromises();

    expect(withoutAssignRole.find('[data-testid="user-role-select"]').attributes('disabled'))
      .toBeDefined();
  });

  it('hides management actions for view-only users', async () => {
    const wrapper = await mountLoadedPage();
    grantFullPermissions();

    expect(wrapper.find('[data-testid="create-user"]').exists()).toBe(true);
    expect(wrapper.find('[data-testid="edit-user-10"]').exists()).toBe(true);
    wrapper.unmount();

    const viewOnly = mountPage(['system:user:list'], ['USER']);
    await flushPromises();

    expect(viewOnly.find('[data-testid="create-user"]').exists()).toBe(false);
    expect(viewOnly.find('[data-testid="edit-user-10"]').exists()).toBe(false);
    expect(viewOnly.find('[data-testid="delete-user-10"]').exists()).toBe(false);
    expect(viewOnly.text()).toContain('new.user');
  });
});
