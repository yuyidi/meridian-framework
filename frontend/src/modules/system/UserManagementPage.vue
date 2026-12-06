<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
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
import type {
  OrgTreeResponse,
  RoleSummaryResponse,
  UserCreateRequest,
  UserPageResponse,
  UserUpdateRequest,
} from '@/api/system/types';
import {
  Button,
} from '@/components/ui/button';
import {
  Input,
} from '@/components/ui/input';
import ConfirmDialog from '@/components/business/ConfirmDialog.vue';
import DataTable from '@/components/business/DataTable.vue';
import DataToolbar from '@/components/business/DataToolbar.vue';
import FormDrawer from '@/components/business/FormDrawer.vue';
import PageHeader from '@/components/business/PageHeader.vue';
import PaginationBar from '@/components/business/PaginationBar.vue';
import StatusBadge from '@/components/business/StatusBadge.vue';
import { usePermissionStore } from '@/stores/permission-store';

function userRow(row: Record<string, unknown>): UserPageResponse {
  return row as unknown as UserPageResponse;
}

function flattenOrganizations(nodes: OrgTreeResponse[]): OrgTreeResponse[] {
  return nodes.flatMap((organization) => [
    organization,
    ...flattenOrganizations(organization.children),
  ]);
}

interface UserFormState {
  username: string;
  nickname: string;
  password: string;
  email: string;
  phone: string;
  orgId: string;
  roleIds: string[];
  status: number;
  remark: string;
}

const permissions = usePermissionStore();

const users = ref<UserPageResponse[]>([]);
const roles = ref<RoleSummaryResponse[]>([]);
const organizations = ref<OrgTreeResponse[]>([]);
const loading = ref(false);
const saving = ref(false);
const pageError = ref<string | null>(null);
const formError = ref<string | null>(null);

const page = ref(1);
const size = ref(20);
const total = ref(0);
const searchKeyword = ref('');

const formOpen = ref(false);
const formMode = ref<'create' | 'edit'>('create');
const editingUserId = ref<string | null>(null);

const roleDrawerOpen = ref(false);
const roleUserId = ref<string | null>(null);
const roleSaving = ref(false);
const roleError = ref<string | null>(null);
const assignedRoleIds = ref<string[]>([]);

const resetOpen = ref(false);
const resetUserId = ref<string | null>(null);
const resetPassword = ref('');
const resetSaving = ref(false);

type ConfirmMode = 'status' | 'delete';
const confirmOpen = ref(false);
const confirmMode = ref<ConfirmMode>('status');
const confirmUser = ref<UserPageResponse | null>(null);

const form = reactive<UserFormState>({
  username: '',
  nickname: '',
  password: '',
  email: '',
  phone: '',
  orgId: '',
  roleIds: [],
  status: 1,
  remark: '',
});

const columns = [
  { key: 'username', label: '用户名' },
  { key: 'nickname', label: '昵称' },
  { key: 'email', label: '邮箱' },
  { key: 'phone', label: '手机号' },
  { key: 'status', label: '状态' },
  { key: 'actions', label: '操作', align: 'right' as const },
];

const organizationOptions = computed<OrgTreeResponse[]>(() => flattenOrganizations(organizations.value));

const canCreate = computed(() => permissions.hasPermission('system:user:create')
  && permissions.hasPermission('system:user:assign-role'));
const canUpdate = computed(() => permissions.hasPermission('system:user:update'));
const canDelete = computed(() => permissions.hasPermission('system:user:delete'));
const canAssignRoles = computed(() => permissions.hasPermission('system:user:assign-role'));
const canResetPassword = computed(() => permissions.hasPermission('system:user:reset-password'));

const confirmTitle = computed(() => {
  if (confirmMode.value === 'delete') {
    return '删除用户';
  }
  return confirmUser.value?.status === 1 ? '禁用用户' : '启用用户';
});

const confirmDescription = computed(() => {
  if (confirmMode.value === 'delete') {
    return `确定删除 ${confirmUser.value?.nickname || confirmUser.value?.username} 吗？`;
  }
  return `确定${confirmUser.value?.status === 1 ? '禁用' : '启用'} ${
    confirmUser.value?.nickname || confirmUser.value?.username
  } 吗？`;
});

async function refreshUsers() {
  loading.value = true;
  pageError.value = null;

  try {
    const result = await loadUsers({
      page: page.value,
      size: size.value,
      keyword: searchKeyword.value || undefined,
    });
    users.value = result.records;
    total.value = result.total;
    page.value = result.page;
    size.value = result.size;
  } catch (error) {
    pageError.value = error instanceof Error ? error.message : '无法加载用户列表';
  } finally {
    loading.value = false;
  }
}

async function loadReferenceData() {
  const [roleResult, organizationResult] = await Promise.all([
    canAssignRoles.value ? loadRoles() : Promise.resolve([]),
    loadOrganizations(),
  ]);
  roles.value = roleResult;
  organizations.value = organizationResult;
}

function applySearch() {
  page.value = 1;
  void refreshUsers();
}

function openCreateForm() {
  formMode.value = 'create';
  editingUserId.value = null;
  form.username = '';
  form.nickname = '';
  form.password = '';
  form.email = '';
  form.phone = '';
  form.orgId = organizations.value[0]?.id ?? '';
  form.roleIds = [];
  form.status = 1;
  form.remark = '';
  formError.value = null;
  formOpen.value = true;
}

async function openEditForm(user: UserPageResponse) {
  formMode.value = 'edit';
  editingUserId.value = user.id;
  formError.value = null;
  formOpen.value = true;

  try {
    const detail = await loadUser(user.id);
    form.username = detail.username;
    form.nickname = detail.nickname;
    form.password = '';
    form.email = detail.email ?? '';
    form.phone = detail.phone ?? '';
    form.orgId = detail.orgId;
    form.roleIds = detail.roleIds;
    form.status = detail.status;
    form.remark = detail.remark ?? '';
  } catch (error) {
    formOpen.value = false;
    pageError.value = error instanceof Error ? error.message : '无法加载用户详情';
  }
}

function nullIfEmpty(value: string): string | null {
  return value.trim().length > 0 ? value.trim() : null;
}

async function submitUserForm() {
  formError.value = null;

  if (form.nickname.trim().length === 0) {
    formError.value = '昵称不能为空';
    return;
  }
  if (form.orgId.length === 0) {
    formError.value = '请选择组织';
    return;
  }
  if (form.roleIds.length === 0) {
    formError.value = '请至少选择一个角色';
    return;
  }

  if (formMode.value === 'create') {
    if (form.username.trim().length < 3) {
      formError.value = '用户名至少 3 个字符';
      return;
    }
    if (form.password.length < 8) {
      formError.value = '初始密码至少 8 个字符';
      return;
    }

    const request: UserCreateRequest = {
      username: form.username.trim(),
      nickname: form.nickname.trim(),
      password: form.password,
      email: nullIfEmpty(form.email),
      phone: nullIfEmpty(form.phone),
      orgId: form.orgId,
      roleIds: form.roleIds,
      status: form.status,
      remark: nullIfEmpty(form.remark),
    };

    saving.value = true;
    try {
      await createUser(request);
      formOpen.value = false;
      await refreshUsers();
    } catch (error) {
      formError.value = error instanceof Error ? error.message : '无法创建用户';
    } finally {
      saving.value = false;
    }
    return;
  }

  if (editingUserId.value === null) {
    formError.value = '用户 ID 缺失';
    return;
  }

  const request: UserUpdateRequest = {
    nickname: form.nickname.trim(),
    email: nullIfEmpty(form.email),
    phone: nullIfEmpty(form.phone),
    orgId: form.orgId,
    roleIds: form.roleIds,
    remark: nullIfEmpty(form.remark),
  };

  saving.value = true;
  try {
    await updateUser(editingUserId.value, request);
    formOpen.value = false;
    await refreshUsers();
  } catch (error) {
    formError.value = error instanceof Error ? error.message : '无法更新用户';
  } finally {
    saving.value = false;
  }
}

async function openRoleDrawer(user: UserPageResponse) {
  roleUserId.value = user.id;
  roleError.value = null;
  roleDrawerOpen.value = true;

  try {
    const result = await getUserRoles(user.id);
    assignedRoleIds.value = result.roleIds;
  } catch (error) {
    roleDrawerOpen.value = false;
    pageError.value = error instanceof Error ? error.message : '无法加载用户角色';
  }
}

async function submitRoleAssignment() {
  if (roleUserId.value === null) {
    roleError.value = '用户 ID 缺失';
    return;
  }
  if (assignedRoleIds.value.length === 0) {
    roleError.value = '请至少选择一个角色';
    return;
  }

  roleSaving.value = true;
  try {
    await assignUserRoles(roleUserId.value, assignedRoleIds.value);
    roleDrawerOpen.value = false;
    await refreshUsers();
  } catch (error) {
    roleError.value = error instanceof Error ? error.message : '无法保存用户角色';
  } finally {
    roleSaving.value = false;
  }
}

function openStatusConfirm(user: UserPageResponse) {
  confirmMode.value = 'status';
  confirmUser.value = user;
  confirmOpen.value = true;
}

function openDeleteConfirm(user: UserPageResponse) {
  confirmMode.value = 'delete';
  confirmUser.value = user;
  confirmOpen.value = true;
}

async function confirmAction() {
  if (confirmUser.value === null) {
    return;
  }

  const user = confirmUser.value;
  confirmOpen.value = false;

  try {
    if (confirmMode.value === 'delete') {
      await deleteUser(user.id);
    } else {
      await changeUserStatus(user.id, user.status === 1 ? 0 : 1);
    }
    await refreshUsers();
  } catch (error) {
    pageError.value = error instanceof Error ? error.message : '操作失败';
  }
}

function openResetDrawer(user: UserPageResponse) {
  resetUserId.value = user.id;
  resetPassword.value = '';
  formError.value = null;
  resetOpen.value = true;
}

async function submitResetPassword() {
  if (resetPassword.value.length < 8) {
    formError.value = '新密码至少 8 个字符';
    return;
  }
  if (resetUserId.value === null) {
    formError.value = '用户 ID 缺失';
    return;
  }

  resetSaving.value = true;
  try {
    await resetUserPassword(resetUserId.value, resetPassword.value);
    resetOpen.value = false;
  } catch (error) {
    formError.value = error instanceof Error ? error.message : '无法重置密码';
  } finally {
    resetSaving.value = false;
  }
}

onMounted(async () => {
  await Promise.all([refreshUsers(), loadReferenceData().catch((error: unknown) => {
    pageError.value = error instanceof Error ? error.message : '无法加载基础数据';
  })]);
});
</script>

<template>
  <div class="mx-auto max-w-7xl">
    <PageHeader
      title="用户管理"
      description="维护账号、组织归属、角色授权和账号状态。"
    >
      <template #action>
        <Button
          v-if="canCreate"
          type="button"
          data-testid="create-user"
          @click="openCreateForm"
        >创建用户</Button>
      </template>
    </PageHeader>

    <p
      v-if="pageError"
      data-testid="page-error"
      role="alert"
      class="mb-4 rounded-[var(--radius-control)] border border-[var(--color-danger)] bg-[var(--color-danger-subtle)] px-4 py-3 text-sm text-[var(--color-danger)]"
    >{{ pageError }}</p>

    <DataToolbar
      v-model:search="searchKeyword"
      :loading="loading"
      placeholder="搜索用户名、昵称、邮箱或手机号"
      @search="applySearch"
    />

    <DataTable
      :columns="columns"
      :rows="users"
      :loading="loading"
      :error="undefined"
      empty="暂无用户"
    >
      <template #cell-username="{ row }">
        <span class="font-medium">{{ row.username }}</span>
      </template>
      <template #cell-nickname="{ row }">
        <span>{{ row.nickname }}</span>
      </template>
      <template #cell-email="{ value }">
        <span>{{ value ?? '—' }}</span>
      </template>
      <template #cell-phone="{ value }">
        <span>{{ value ?? '—' }}</span>
      </template>
      <template #cell-status="{ row }">
        <StatusBadge :status="Number(row.status)" />
      </template>
      <template #cell-actions="{ row }">
        <div class="flex justify-end gap-2">
          <Button
            v-if="canUpdate"
            type="button"
            variant="outline"
            :data-testid="`edit-user-${row.id}`"
            @click="openEditForm(userRow(row))"
          >编辑</Button>
          <Button
            v-if="canAssignRoles"
            type="button"
            variant="outline"
            :data-testid="`roles-user-${row.id}`"
            @click="openRoleDrawer(userRow(row))"
          >角色</Button>
          <Button
            v-if="canResetPassword"
            type="button"
            variant="outline"
            :data-testid="`reset-user-${row.id}`"
            @click="openResetDrawer(userRow(row))"
          >重置密码</Button>
          <Button
            v-if="canUpdate"
            type="button"
            variant="outline"
            :data-testid="`status-user-${row.id}`"
            @click="openStatusConfirm(userRow(row))"
          >{{ row.status === 1 ? '禁用' : '启用' }}</Button>
          <Button
            v-if="canDelete"
            type="button"
            variant="ghost"
            :data-testid="`delete-user-${row.id}`"
            class="text-[var(--color-danger)]"
            @click="openDeleteConfirm(userRow(row))"
          >删除</Button>
        </div>
      </template>
    </DataTable>

    <PaginationBar
      v-model:page="page"
      :size="size"
      :total="total"
      @update:page="refreshUsers"
    />

    <FormDrawer
      v-model:open="formOpen"
      :title="formMode === 'create' ? '创建用户' : '编辑用户'"
      :saving="saving"
      form-test-id="user-form"
      @close="formOpen = false"
      @submit="submitUserForm"
    >
      <div class="space-y-4">
        <p
          v-if="formError"
          data-testid="page-error"
          role="alert"
          class="rounded-[var(--radius-control)] border border-[var(--color-danger)] bg-[var(--color-danger-subtle)] px-4 py-3 text-sm text-[var(--color-danger)]"
        >{{ formError }}</p>

        <label v-if="formMode === 'create'" class="block space-y-1.5">
          <span class="text-sm text-text-secondary">用户名</span>
          <Input
            v-model="form.username"
            data-testid="user-username"
            required
            placeholder="请输入用户名"
          />
        </label>

        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">昵称</span>
          <Input
            v-model="form.nickname"
            data-testid="user-nickname"
            required
            placeholder="请输入昵称"
          />
        </label>

        <label v-if="formMode === 'create'" class="block space-y-1.5">
          <span class="text-sm text-text-secondary">初始密码</span>
          <Input
            v-model="form.password"
            data-testid="user-password"
            required
            type="password"
            placeholder="至少 8 个字符"
          />
        </label>

        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">邮箱</span>
          <Input
            v-model="form.email"
            data-testid="user-email"
            type="email"
            placeholder="请输入邮箱"
          />
        </label>

        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">手机号</span>
          <Input
            v-model="form.phone"
            data-testid="user-phone"
            placeholder="请输入手机号"
          />
        </label>

        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">组织</span>
          <select
            v-model="form.orgId"
            data-testid="user-org"
            required
            class="h-9 w-full rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 text-sm text-text-primary outline-none focus:ring-2 focus:ring-[var(--color-border-focus)]"
          >
            <option value="" disabled>请选择组织</option>
            <option v-for="organization in organizationOptions" :key="organization.id" :value="organization.id">
              {{ organization.name }}
            </option>
          </select>
        </label>

        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">角色</span>
          <select
            v-model="form.roleIds"
            data-testid="user-role-select"
            multiple
            required
            :disabled="!canAssignRoles"
            class="h-28 w-full rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 text-sm text-text-primary outline-none focus:ring-2 focus:ring-[var(--color-border-focus)]"
          >
            <option v-for="role in roles" :key="role.id" :value="role.id">
              {{ role.name }}（{{ role.code }}）
            </option>
          </select>
        </label>

        <label v-if="formMode === 'create'" class="block space-y-1.5">
          <span class="text-sm text-text-secondary">状态</span>
          <select
            v-model="form.status"
            class="h-9 w-full rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 text-sm text-text-primary outline-none focus:ring-2 focus:ring-[var(--color-border-focus)]"
          >
            <option :value="1">启用</option>
            <option :value="0">禁用</option>
          </select>
        </label>

        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">备注</span>
          <Input v-model="form.remark" placeholder="选填" />
        </label>
      </div>
    </FormDrawer>

    <FormDrawer
      v-model:open="roleDrawerOpen"
      title="分配角色"
      :saving="roleSaving"
      form-test-id="user-role-form"
      @close="roleDrawerOpen = false"
      @submit="submitRoleAssignment"
    >
      <div class="space-y-4">
        <p v-if="roleError" role="alert" class="text-sm text-[var(--color-danger)]">{{ roleError }}</p>
        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">角色</span>
          <select
            v-model="assignedRoleIds"
            data-testid="user-role-select"
            multiple
            required
            class="h-32 w-full rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 text-sm text-text-primary outline-none focus:ring-2 focus:ring-[var(--color-border-focus)]"
          >
            <option v-for="role in roles" :key="role.id" :value="role.id">
              {{ role.name }}（{{ role.code }}）
            </option>
          </select>
        </label>
      </div>
    </FormDrawer>

    <FormDrawer
      v-model:open="resetOpen"
      title="重置密码"
      :saving="resetSaving"
      form-test-id="reset-password-form"
      @close="resetOpen = false"
      @submit="submitResetPassword"
    >
      <div class="space-y-4">
        <p
          v-if="formError"
          data-testid="page-error"
          role="alert"
          class="rounded-[var(--radius-control)] border border-[var(--color-danger)] bg-[var(--color-danger-subtle)] px-4 py-3 text-sm text-[var(--color-danger)]"
        >{{ formError }}</p>
        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">新密码</span>
          <Input
            v-model="resetPassword"
            data-testid="reset-password-input"
            required
            type="password"
            placeholder="至少 8 个字符"
          />
        </label>
      </div>
    </FormDrawer>

    <ConfirmDialog
      v-model:open="confirmOpen"
      :title="confirmTitle"
      :description="confirmDescription"
      :confirm-text="confirmMode === 'delete' ? '删除' : '确认'"
      :danger="confirmMode === 'delete'"
      @confirm="confirmAction"
      @cancel="confirmOpen = false"
    />
  </div>
</template>
