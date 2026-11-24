<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import { createMenu, deleteMenu, loadMenus, updateMenu } from '@/api/system/menu';
import type { MenuDetailResponse, MenuSaveRequest } from '@/api/system/types';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import ConfirmDialog from '@/components/business/ConfirmDialog.vue';
import DataToolbar from '@/components/business/DataToolbar.vue';
import FormDrawer from '@/components/business/FormDrawer.vue';
import PageHeader from '@/components/business/PageHeader.vue';
import StatusBadge from '@/components/business/StatusBadge.vue';
import { usePermissionStore } from '@/stores/permission-store';

interface MenuFormState {
  name: string;
  type: number;
  parentId: string | null;
  routePath: string;
  componentKey: string;
  permission: string;
  icon: string;
  sort: number;
  visible: boolean;
  status: number;
  remark: string;
}

interface MenuRow extends MenuDetailResponse {
  depth: number;
}

const permissions = usePermissionStore();

const menus = ref<MenuDetailResponse[]>([]);
const loading = ref(false);
const saving = ref(false);
const pageError = ref<string | null>(null);
const menuError = ref<string | null>(null);
const search = ref('');

const formOpen = ref(false);
const formMode = ref<'create' | 'edit'>('create');
const editingMenuId = ref<string | null>(null);

const confirmOpen = ref(false);
const deletingMenu = ref<MenuDetailResponse | null>(null);

const menuForm = reactive<MenuFormState>({
  name: '',
  type: 1,
  parentId: null,
  routePath: '',
  componentKey: '',
  permission: '',
  icon: '',
  sort: 0,
  visible: true,
  status: 1,
  remark: '',
});


const canCreate = computed(() => permissions.hasPermission('system:menu:create'));
const canUpdate = computed(() => permissions.hasPermission('system:menu:update'));
const canDelete = computed(() => permissions.hasPermission('system:menu:delete'));

const menuRows = computed<MenuRow[]>(() => flattenMenus(menus.value));

const filteredMenuRows = computed<MenuRow[]>(() => {
  const keyword = search.value.trim().toLowerCase();
  if (keyword.length === 0) {
    return menuRows.value;
  }
  return menuRows.value.filter((menu) => {
    const content = `${menu.name}${menu.routePath ?? ''}${menu.permission ?? ''}`.toLowerCase();
    return content.includes(keyword);
  });
});

const parentOptions = computed<MenuRow[]>(() => {
  if (editingMenuId.value === null) {
    return menuRows.value;
  }
  const excludedIds = new Set(collectDescendantIds(editingMenuId.value));
  return menuRows.value.filter((menu) => !excludedIds.has(menu.id));
});

function flattenMenus(nodes: MenuDetailResponse[], depth = 0): MenuRow[] {
  return nodes.flatMap((menu) => [
    { ...menu, depth },
    ...flattenMenus(menu.children, depth + 1),
  ]);
}

function collectDescendantIds(menuId: string): string[] {
  const menu = menuRows.value.find((item) => item.id === menuId);
  if (menu === undefined) {
    return [menuId];
  }
  return [menuId, ...menu.children.flatMap((child) => collectDescendantIds(child.id))];
}

function menuRow(row: MenuDetailResponse): MenuRow {
  return row as MenuRow;
}

function typeLabel(type: number): string {
  if (type === 1) return '目录';
  if (type === 2) return '菜单';
  return '按钮';
}

function nullIfEmpty(value: string): string | null {
  return value.trim().length > 0 ? value.trim() : null;
}

async function refreshMenus() {
  loading.value = true;
  pageError.value = null;

  try {
    menus.value = await loadMenus();
  } catch (error) {
    pageError.value = error instanceof Error ? error.message : '无法加载菜单树';
  } finally {
    loading.value = false;
  }
}

function openCreateForm() {
  formMode.value = 'create';
  editingMenuId.value = null;
  menuForm.name = '';
  menuForm.type = 1;
  menuForm.parentId = null;
  menuForm.routePath = '';
  menuForm.componentKey = '';
  menuForm.permission = '';
  menuForm.icon = '';
  menuForm.sort = 0;
  menuForm.visible = true;
  menuForm.status = 1;
  menuForm.remark = '';
  menuError.value = null;
  formOpen.value = true;
}

function openEditForm(menu: MenuDetailResponse) {
  formMode.value = 'edit';
  editingMenuId.value = menu.id;
  menuForm.name = menu.name;
  menuForm.type = menu.type;
  menuForm.parentId = menu.parentId;
  menuForm.routePath = menu.routePath ?? '';
  menuForm.componentKey = menu.componentKey ?? '';
  menuForm.permission = menu.permission ?? '';
  menuForm.icon = menu.icon ?? '';
  menuForm.sort = menu.sort;
  menuForm.visible = menu.visible;
  menuForm.status = menu.status;
  menuForm.remark = menu.remark ?? '';
  menuError.value = null;
  formOpen.value = true;
}

function buildRequest(): MenuSaveRequest | null {
  if (menuForm.name.trim().length === 0) {
    menuError.value = '菜单名称不能为空';
    return null;
  }

  if (menuForm.type === 2) {
    if (menuForm.routePath.trim().length === 0 || menuForm.componentKey.trim().length === 0) {
      menuError.value = '菜单类型的路由和组件标识不能为空';
      return null;
    }
  }

  if (menuForm.type === 3 && menuForm.permission.trim().length === 0) {
    menuError.value = '按钮类型的权限编码不能为空';
    return null;
  }

  return {
    name: menuForm.name.trim(),
    type: menuForm.type,
    parentId: menuForm.parentId,
    routePath: menuForm.type === 2 ? menuForm.routePath.trim() : null,
    componentKey: menuForm.type === 2 ? menuForm.componentKey.trim() : null,
    permission: menuForm.type === 3 ? menuForm.permission.trim() : (menuForm.type === 2 ? nullIfEmpty(menuForm.permission) : null),
    icon: nullIfEmpty(menuForm.icon),
    sort: menuForm.sort,
    visible: menuForm.visible,
    status: menuForm.status,
    remark: nullIfEmpty(menuForm.remark),
  };
}

async function submitMenuForm() {
  menuError.value = null;
  const request = buildRequest();
  if (request === null) {
    return;
  }

  saving.value = true;
  try {
    if (formMode.value === 'create') {
      await createMenu(request);
    } else if (editingMenuId.value !== null) {
      await updateMenu(editingMenuId.value, request);
    } else {
      menuError.value = '菜单 ID 缺失';
      return;
    }
    formOpen.value = false;
    await refreshMenus();
  } catch (error) {
    menuError.value = error instanceof Error ? error.message : '无法保存菜单';
  } finally {
    saving.value = false;
  }
}

function openDeleteConfirm(menu: MenuDetailResponse) {
  deletingMenu.value = menu;
  confirmOpen.value = true;
}

async function deleteConfirmedMenu() {
  if (deletingMenu.value === null) {
    return;
  }

  const menu = deletingMenu.value;
  confirmOpen.value = false;

  try {
    await deleteMenu(menu.id);
    await refreshMenus();
  } catch (error) {
    menuError.value = error instanceof Error ? error.message : '无法删除菜单';
  }
}

onMounted(() => {
  void refreshMenus();
});
</script>

<template>
  <div class="mx-auto max-w-7xl">
    <PageHeader
      title="菜单管理"
      description="维护导航目录、页面菜单和按钮操作权限。"
    >
      <template #action>
        <Button
          v-if="canCreate"
          type="button"
          data-testid="create-menu"
          @click="openCreateForm"
        >创建菜单</Button>
      </template>
    </PageHeader>

    <p
      v-if="pageError"
      data-testid="menu-error"
      role="alert"
      class="mb-4 rounded-[var(--radius-control)] border border-[var(--color-danger)] bg-[var(--color-danger-subtle)] px-4 py-3 text-sm text-[var(--color-danger)]"
    >{{ pageError }}</p>

    <p
      v-if="menuError"
      data-testid="menu-error"
      role="alert"
      class="mb-4 rounded-[var(--radius-control)] border border-[var(--color-danger)] bg-[var(--color-danger-subtle)] px-4 py-3 text-sm text-[var(--color-danger)]"
    >{{ menuError }}</p>

    <DataToolbar
      v-model:search="search"
      :loading="loading"
      placeholder="搜索菜单名称、路由或权限"
    />

    <div class="overflow-hidden rounded-[var(--radius-card)] border border-border-default bg-surface-raised shadow-[var(--shadow-card)]">
      <div class="border-b border-border-default bg-surface-subtle px-4 py-3">
        <div class="grid grid-cols-[minmax(220px,1.4fr)_80px_minmax(240px,1.6fr)_100px_180px] gap-4 text-sm font-medium text-text-secondary">
          <span>名称</span>
          <span>类型</span>
          <span>路由 / 权限</span>
          <span>状态</span>
          <span class="text-right">操作</span>
        </div>
      </div>

      <div
        v-for="menu in filteredMenuRows"
        :key="menu.id"
        :data-testid="`menu-row-${menu.id}`"
        :data-depth="menu.depth"
        class="grid grid-cols-[minmax(220px,1.4fr)_80px_minmax(240px,1.6fr)_100px_180px] items-center gap-4 border-b border-border-default px-4 py-3 last:border-b-0 hover:bg-surface-subtle/60"
      >
        <div class="min-w-0">
          <span
            class="block truncate text-sm font-medium text-text-primary"
            :style="{ paddingLeft: `${menu.depth * 20}px` }"
          >{{ menu.name }}</span>
        </div>
        <span class="text-xs text-text-secondary">{{ typeLabel(menu.type) }}</span>
        <div class="min-w-0 space-y-1">
          <p v-if="menu.routePath" class="truncate text-sm text-text-primary">{{ menu.routePath }}</p>
          <p v-if="menu.permission" class="truncate text-xs text-text-tertiary">{{ menu.permission }}</p>
          <p v-if="menu.routePath === null && menu.permission === null" class="text-sm text-text-tertiary">—</p>
        </div>
        <StatusBadge :status="menu.status" />
        <div class="flex justify-end gap-2">
          <Button
            v-if="canUpdate"
            type="button"
            variant="outline"
            :data-testid="`edit-menu-${menu.id}`"
            @click="openEditForm(menuRow(menu))"
          >编辑</Button>
          <Button
            v-if="canDelete"
            type="button"
            variant="ghost"
            class="text-[var(--color-danger)]"
            :data-testid="`delete-menu-${menu.id}`"
            @click="openDeleteConfirm(menuRow(menu))"
          >删除</Button>
        </div>
      </div>

      <div v-if="!loading && filteredMenuRows.length === 0" class="px-4 py-12 text-center">
        <p class="text-sm text-text-secondary">暂无菜单</p>
      </div>

      <div v-if="loading" class="px-4 py-12 text-center">
        <p class="text-sm text-text-secondary">加载中…</p>
      </div>
    </div>

    <FormDrawer
      v-model:open="formOpen"
      :title="formMode === 'create' ? '创建菜单' : '编辑菜单'"
      :saving="saving"
      form-test-id="menu-form"
      @close="formOpen = false"
      @submit="submitMenuForm"
    >
      <div class="space-y-4">
        <p
          v-if="menuError && formOpen"
          role="alert"
          class="rounded-[var(--radius-control)] border border-[var(--color-danger)] bg-[var(--color-danger-subtle)] px-4 py-3 text-sm text-[var(--color-danger)]"
        >{{ menuError }}</p>

        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">名称</span>
          <Input
            v-model="menuForm.name"
            data-testid="menu-name"
            required
            placeholder="请输入菜单名称"
          />
        </label>

        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">类型</span>
          <select
            v-model="menuForm.type"
            data-testid="menu-type"
            class="h-9 w-full rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 text-sm text-text-primary outline-none focus:ring-2 focus:ring-[var(--color-border-focus)]"
          >
            <option :value="1">目录</option>
            <option :value="2">菜单</option>
            <option :value="3">按钮</option>
          </select>
        </label>

        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">父级</span>
          <select
            v-model="menuForm.parentId"
            data-testid="menu-parent"
            class="h-9 w-full rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 text-sm text-text-primary outline-none focus:ring-2 focus:ring-[var(--color-border-focus)]"
          >
            <option :value="null">根级</option>
            <option v-for="parent in parentOptions" :key="parent.id" :value="parent.id">
              {{ parent.name }}
            </option>
          </select>
        </label>

        <label v-if="menuForm.type === 2" class="block space-y-1.5">
          <span class="text-sm text-text-secondary">路由</span>
          <Input
            v-model="menuForm.routePath"
            data-testid="menu-route"
            required
            placeholder="/system/example"
          />
        </label>

        <label v-if="menuForm.type === 2" class="block space-y-1.5">
          <span class="text-sm text-text-secondary">组件标识</span>
          <Input
            v-model="menuForm.componentKey"
            data-testid="menu-component"
            required
            placeholder="system/example/index"
          />
        </label>

        <label v-if="menuForm.type === 3" class="block space-y-1.5">
          <span class="text-sm text-text-secondary">权限编码</span>
          <Input
            v-model="menuForm.permission"
            data-testid="menu-permission"
            required
            placeholder="system:example:view"
          />
        </label>

        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">排序</span>
          <input
            v-model.number="menuForm.sort"
            type="number"
            class="h-9 w-full rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 text-sm text-text-primary outline-none focus:ring-2 focus:ring-[var(--color-border-focus)]"
          >
        </label>

        <label class="flex items-center gap-3">
          <input v-model="menuForm.visible" type="checkbox">
          <span class="text-sm text-text-secondary">在导航中显示</span>
        </label>

        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">状态</span>
          <select
            v-model="menuForm.status"
            class="h-9 w-full rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 text-sm text-text-primary outline-none focus:ring-2 focus:ring-[var(--color-border-focus)]"
          >
            <option :value="1">启用</option>
            <option :value="0">禁用</option>
          </select>
        </label>

        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">备注</span>
          <Input v-model="menuForm.remark" placeholder="选填" />
        </label>
      </div>
    </FormDrawer>

    <ConfirmDialog
      v-model:open="confirmOpen"
      title="删除菜单"
      :description="`确定删除 ${deletingMenu?.name || ''} 吗？`"
      confirm-text="删除"
      danger
      @confirm="deleteConfirmedMenu"
      @cancel="confirmOpen = false"
    />
  </div>
</template>
