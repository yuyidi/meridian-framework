<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import {
  assignRoleMenus,
  createRole,
  deleteRole,
  getRoleMenus,
  loadRoles,
  updateRole,
  ROLE_DATA_SCOPES,
} from '@/api/system/role';
import { loadMenus } from '@/api/system/menu';
import type {
  MenuDetailResponse,
  RoleCreateRequest,
  RoleDataScope,
  RoleSummaryResponse,
  RoleUpdateRequest,
} from '@/api/system/types';
import AForm from '@arco-design/web-vue/es/form';
import AFormItem from '@arco-design/web-vue/es/form/form-item';
import AOption from '@arco-design/web-vue/es/select/option';
import ASelect from '@arco-design/web-vue/es/select';
import '@arco-design/web-vue/es/form/style/css.js';
import '@arco-design/web-vue/es/select/style/css.js';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import ConfirmDialog from '@/components/business/ConfirmDialog.vue';
import DataTable from '@/components/business/DataTable.vue';
import DataToolbar from '@/components/business/DataToolbar.vue';
import FormDrawer from '@/components/business/FormDrawer.vue';
import PageHeader from '@/components/business/PageHeader.vue';
import StatusBadge from '@/components/business/StatusBadge.vue';
import { usePermissionStore } from '@/stores/permission-store';

interface RoleFormState {
  name: string;
  code: string;
  description: string;
  status: number;
  dataScope: RoleDataScope;
}

interface MenuRow extends MenuDetailResponse {
  depth: number;
}

const BUILT_IN_ROLE_CODES = new Set(['SUPER_ADMIN', 'SYSTEM_ADMIN', 'USER']);
const ROLE_CODE_PATTERN = /^[A-Z][A-Z0-9_]{1,63}$/;
const ROLE_DATA_SCOPE_LABELS: Record<RoleDataScope, string> = {
  ALL: '全部数据',
  ORG_AND_CHILDREN: '本组织及下级组织',
  ORG_ONLY: '仅本组织',
  SELF: '仅本人数据',
};

const permissions = usePermissionStore();

const roles = ref<RoleSummaryResponse[]>([]);
const menus = ref<MenuDetailResponse[]>([]);
const loading = ref(false);
const saving = ref(false);
const pageError = ref<string | null>(null);
const roleError = ref<string | null>(null);

const search = ref('');

const roleFormOpen = ref(false);
const roleFormMode = ref<'create' | 'edit'>('create');
const editingRoleId = ref<string | null>(null);

const menuDrawerOpen = ref(false);
const menuRoleId = ref<string | null>(null);
const menuSaving = ref(false);
const menuError = ref<string | null>(null);
const selectedMenuIds = ref<string[]>([]);

const confirmOpen = ref(false);
const deletingRole = ref<RoleSummaryResponse | null>(null);

const roleForm = reactive<RoleFormState>({
  name: '',
  code: '',
  description: '',
  status: 1,
  dataScope: 'SELF',
});

const columns = [
  { key: 'name', label: '角色名称' },
  { key: 'code', label: '角色编码' },
  { key: 'dataScope', label: '数据范围' },
  { key: 'status', label: '状态' },
  { key: 'actions', label: '操作', align: 'right' as const },
];

const menuRows = computed<MenuRow[]>(() => flattenMenus(menus.value));

const canCreate = computed(() => permissions.hasPermission('system:role:create'));
const canUpdate = computed(() => permissions.hasPermission('system:role:update'));
const canDelete = computed(() => permissions.hasPermission('system:role:delete'));
const canAssignMenus = computed(() => permissions.hasPermission('system:role:assign-menu'));

const filteredRoles = computed(() => {
  const keyword = search.value.trim().toLowerCase();
  if (keyword.length === 0) {
    return roles.value;
  }
  return roles.value.filter((role) => {
    const content = `${role.name}${role.code}`.toLowerCase();
    return content.includes(keyword);
  });
});

const visibleRoles = computed<Record<string, unknown>[]>(() =>
  filteredRoles.value.map((role) => ({ ...role })),
);

function flattenMenus(nodes: MenuDetailResponse[], depth = 0): MenuRow[] {
  return nodes.flatMap((menu) => [
    { ...menu, depth },
    ...flattenMenus(menu.children, depth + 1),
  ]);
}

function roleRow(row: Record<string, unknown>): RoleSummaryResponse {
  return row as unknown as RoleSummaryResponse;
}

function roleDataScopeLabel(row: Record<string, unknown>): string {
  const dataScope = row.dataScope as RoleDataScope;
  return ROLE_DATA_SCOPE_LABELS[dataScope] ?? '';
}

function isBuiltInRole(role: RoleSummaryResponse): boolean {
  return BUILT_IN_ROLE_CODES.has(role.code);
}

function nullIfEmpty(value: string): string | null {
  return value.trim().length > 0 ? value.trim() : null;
}

async function refreshRoles() {
  loading.value = true;
  pageError.value = null;

  try {
    roles.value = await loadRoles();
  } catch (error) {
    pageError.value = error instanceof Error ? error.message : '无法加载角色列表';
  } finally {
    loading.value = false;
  }
}

async function refreshMenus() {
  menus.value = await loadMenus();
}

function openCreateRole() {
  roleFormMode.value = 'create';
  editingRoleId.value = null;
  roleForm.name = '';
  roleForm.code = '';
  roleForm.description = '';
  roleForm.status = 1;
  roleForm.dataScope = 'SELF';
  roleError.value = null;
  roleFormOpen.value = true;
}

function openEditRole(role: RoleSummaryResponse) {
  roleFormMode.value = 'edit';
  editingRoleId.value = role.id;
  roleForm.name = role.name;
  roleForm.code = role.code;
  roleForm.description = '';
  roleForm.status = role.status;
  roleForm.dataScope = role.dataScope;
  roleError.value = null;
  roleFormOpen.value = true;
}

async function submitRoleForm() {
  roleError.value = null;

  if (roleForm.name.trim().length === 0) {
    roleError.value = '角色名称不能为空';
    return;
  }

  if (roleFormMode.value === 'create') {
    if (!ROLE_CODE_PATTERN.test(roleForm.code.trim())) {
      roleError.value = '角色编码必须以大写字母开头，仅包含大写字母、数字或下划线';
      return;
    }

    const request: RoleCreateRequest = {
      name: roleForm.name.trim(),
      code: roleForm.code.trim(),
      description: nullIfEmpty(roleForm.description),
      status: roleForm.status,
      dataScope: roleForm.dataScope,
    };

    saving.value = true;
    try {
      await createRole(request);
      roleFormOpen.value = false;
      await refreshRoles();
    } catch (error) {
      roleError.value = error instanceof Error ? error.message : '无法创建角色';
    } finally {
      saving.value = false;
    }
    return;
  }

  if (editingRoleId.value === null) {
    roleError.value = '角色 ID 缺失';
    return;
  }

  const request: RoleUpdateRequest = {
    name: roleForm.name.trim(),
    description: nullIfEmpty(roleForm.description),
    status: roleForm.status,
    dataScope: roleForm.dataScope,
  };

  saving.value = true;
  try {
    await updateRole(editingRoleId.value, request);
    roleFormOpen.value = false;
    await refreshRoles();
  } catch (error) {
    roleError.value = error instanceof Error ? error.message : '无法更新角色';
  } finally {
    saving.value = false;
  }
}

async function openMenuDrawer(role: RoleSummaryResponse) {
  menuRoleId.value = role.id;
  menuError.value = null;
  menuDrawerOpen.value = true;

  try {
    const result = await getRoleMenus(role.id);
    selectedMenuIds.value = result.menuIds;
  } catch (error) {
    menuDrawerOpen.value = false;
    pageError.value = error instanceof Error ? error.message : '无法加载角色菜单';
  }
}

function addMenuWithAncestors(menuId: string) {
  const menuById = new Map(menuRows.value.map((menu) => [menu.id, menu]));
  let currentId: string | null = menuId;
  while (currentId !== null) {
    if (!selectedMenuIds.value.includes(currentId)) {
      selectedMenuIds.value.push(currentId);
    }
    currentId = menuById.get(currentId)?.parentId ?? null;
  }
}

function toggleMenu(menu: MenuRow, checked: boolean) {
  if (checked) {
    addMenuWithAncestors(menu.id);
    return;
  }
  selectedMenuIds.value = selectedMenuIds.value.filter((id) => id !== menu.id);
}

async function submitMenuAssignment() {
  if (menuRoleId.value === null) {
    menuError.value = '角色 ID 缺失';
    return;
  }

  const normalizedMenuIds = [...new Set(selectedMenuIds.value)].sort((left, right) => {
    return Number(left) - Number(right);
  });

  if (normalizedMenuIds.length === 0) {
    menuError.value = '请至少选择一个菜单';
    return;
  }

  menuSaving.value = true;
  try {
    await assignRoleMenus(menuRoleId.value, normalizedMenuIds);
    menuDrawerOpen.value = false;
  } catch (error) {
    menuError.value = error instanceof Error ? error.message : '无法保存角色菜单';
  } finally {
    menuSaving.value = false;
  }
}

function openDeleteConfirm(role: RoleSummaryResponse) {
  if (isBuiltInRole(role)) {
    return;
  }
  deletingRole.value = role;
  confirmOpen.value = true;
}

async function deleteConfirmedRole() {
  if (deletingRole.value === null) {
    return;
  }

  const role = deletingRole.value;
  confirmOpen.value = false;

  try {
    await deleteRole(role.id);
    await refreshRoles();
  } catch (error) {
    pageError.value = error instanceof Error ? error.message : '无法删除角色';
  }
}

onMounted(async () => {
  await Promise.all([
    refreshRoles(),
    refreshMenus().catch((error: unknown) => {
      pageError.value = error instanceof Error ? error.message : '无法加载菜单树';
    }),
  ]);
});
</script>

<template>
  <div class="mx-auto max-w-7xl">
    <PageHeader
      title="角色管理"
      description="维护角色定义，并为角色分配可访问菜单和操作权限。"
    >
      <template #action>
        <Button
          v-if="canCreate"
          type="button"
          data-testid="create-role"
          @click="openCreateRole"
        >创建角色</Button>
      </template>
    </PageHeader>

    <p
      v-if="pageError"
      data-testid="role-error"
      role="alert"
      class="mb-4 rounded-[var(--radius-control)] border border-[var(--color-danger)] bg-[var(--color-danger-subtle)] px-4 py-3 text-sm text-[var(--color-danger)]"
    >{{ pageError }}</p>

    <DataToolbar
      v-model:search="search"
      :loading="loading"
      placeholder="搜索角色名称或编码"
    />

    <DataTable
      :columns="columns"
      :rows="visibleRoles"
      :loading="loading"
      :error="undefined"
      empty="暂无角色"
    >
      <template #cell-name="{ row }">
        <span class="font-medium">{{ row.name }}</span>
      </template>
      <template #cell-code="{ row }">
        <code class="rounded-[var(--radius-control)] bg-surface-subtle px-2 py-1 text-xs">
          {{ row.code }}
        </code>
      </template>
      <template #cell-dataScope="{ row }">
        <span>{{ roleDataScopeLabel(row) }}</span>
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
            :data-testid="`edit-role-${row.id}`"
            @click="openEditRole(roleRow(row))"
          >编辑</Button>
          <Button
            v-if="canAssignMenus"
            type="button"
            variant="outline"
            :data-testid="`menus-role-${row.id}`"
            @click="openMenuDrawer(roleRow(row))"
          >菜单</Button>
          <Button
            v-if="canDelete"
            type="button"
            variant="ghost"
            :data-testid="`delete-role-${row.id}`"
            class="text-[var(--color-danger)]"
            :disabled="isBuiltInRole(roleRow(row))"
            @click="openDeleteConfirm(roleRow(row))"
          >删除</Button>
        </div>
      </template>
    </DataTable>

    <FormDrawer
      v-model:open="roleFormOpen"
      :title="roleFormMode === 'create' ? '创建角色' : '编辑角色'"
      :saving="saving"
      form-test-id="role-form"
      @close="roleFormOpen = false"
      @submit="submitRoleForm"
    >
      <a-form
        :model="roleForm"
        layout="vertical"
        class="space-y-4"
      >
        <p
          v-if="roleError"
          data-testid="role-error"
          role="alert"
          class="rounded-[var(--radius-control)] border border-[var(--color-danger)] bg-[var(--color-danger-subtle)] px-4 py-3 text-sm text-[var(--color-danger)]"
        >{{ roleError }}</p>

        <a-form-item field="name" label="角色名称" required>
          <Input
            v-model="roleForm.name"
            data-testid="role-name"
            required
            placeholder="请输入角色名称"
          />
        </a-form-item>

        <a-form-item v-if="roleFormMode === 'create'" field="code" label="角色编码" required>
          <Input
            v-model="roleForm.code"
            data-testid="role-code"
            required
            placeholder="例如 OPERATOR"
          />
        </a-form-item>

        <a-form-item field="description" label="描述">
          <Input
            v-model="roleForm.description"
            data-testid="role-description"
            placeholder="选填"
          />
        </a-form-item>

        <a-form-item field="dataScope" label="数据范围" required>
          <a-select
            v-model="roleForm.dataScope"
            data-testid="role-data-scope"
            placeholder="请选择数据范围"
          >
            <a-option
              v-for="dataScope in ROLE_DATA_SCOPES"
              :key="dataScope"
              :value="dataScope"
              :label="ROLE_DATA_SCOPE_LABELS[dataScope]"
              :data-testid="`data-scope-option-${dataScope}`"
            >{{ ROLE_DATA_SCOPE_LABELS[dataScope] }}</a-option>
          </a-select>
        </a-form-item>

        <a-form-item field="status" label="状态">
          <select
            v-model="roleForm.status"
            class="h-9 w-full rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 text-sm text-text-primary outline-none focus:ring-2 focus:ring-[var(--color-border-focus)]"
          >
            <option :value="1">启用</option>
            <option :value="0">禁用</option>
          </select>
        </a-form-item>
      </a-form>
    </FormDrawer>

    <FormDrawer
      v-model:open="menuDrawerOpen"
      title="分配菜单"
      :saving="menuSaving"
      form-test-id="role-menu-form"
      @close="menuDrawerOpen = false"
      @submit="submitMenuAssignment"
    >
      <div class="space-y-4">
        <p
          v-if="menuError"
          data-testid="role-error"
          role="alert"
          class="rounded-[var(--radius-control)] border border-[var(--color-danger)] bg-[var(--color-danger-subtle)] px-4 py-3 text-sm text-[var(--color-danger)]"
        >{{ menuError }}</p>

        <div class="space-y-1 rounded-[var(--radius-card)] border border-border-default bg-surface-base p-3">
          <label
            v-for="menu in menuRows"
            :key="menu.id"
            :style="{ paddingLeft: `${menu.depth * 20}px` }"
            class="flex items-center gap-3 rounded-[var(--radius-control)] px-3 py-2 hover:bg-surface-subtle"
          >
            <input
              type="checkbox"
              :data-testid="`menu-checkbox-${menu.id}`"
              :checked="selectedMenuIds.includes(menu.id)"
              @change="toggleMenu(menu, ($event.target as HTMLInputElement).checked)"
            >
            <span class="min-w-0 flex-1">
              <span class="block text-sm font-medium text-text-primary">{{ menu.name }}</span>
              <span v-if="menu.permission" class="block text-xs text-text-tertiary">
                {{ menu.permission }}
              </span>
            </span>
          </label>
        </div>
      </div>
    </FormDrawer>

    <ConfirmDialog
      v-model:open="confirmOpen"
      title="删除角色"
      :description="`确定删除 ${deletingRole?.name || ''} 吗？`"
      confirm-text="删除"
      danger
      @confirm="deleteConfirmedRole"
      @cancel="confirmOpen = false"
    />
  </div>
</template>
