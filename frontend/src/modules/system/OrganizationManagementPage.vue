<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import {
  createOrganization,
  deleteOrganization,
  loadOrganizations,
  updateOrganization,
} from '@/api/system/org';
import type { OrgCreateRequest, OrgTreeResponse, OrgUpdateRequest } from '@/api/system/types';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import ConfirmDialog from '@/components/business/ConfirmDialog.vue';
import DataToolbar from '@/components/business/DataToolbar.vue';
import FormDrawer from '@/components/business/FormDrawer.vue';
import PageHeader from '@/components/business/PageHeader.vue';
import StatusBadge from '@/components/business/StatusBadge.vue';
import { usePermissionStore } from '@/stores/permission-store';

interface OrganizationFormState {
  name: string;
  parentId: string | null;
  sort: number;
  status: number;
  remark: string;
}

interface OrganizationRow extends OrgTreeResponse {
  depth: number;
}

const permissions = usePermissionStore();

const organizations = ref<OrgTreeResponse[]>([]);
const loading = ref(false);
const saving = ref(false);
const pageError = ref<string | null>(null);
const organizationError = ref<string | null>(null);
const search = ref('');

const formOpen = ref(false);
const formMode = ref<'create' | 'edit'>('create');
const editingOrganizationId = ref<string | null>(null);

const confirmOpen = ref(false);
const deletingOrganization = ref<OrgTreeResponse | null>(null);

const organizationForm = reactive<OrganizationFormState>({
  name: '',
  parentId: null,
  sort: 0,
  status: 1,
  remark: '',
});

const canCreate = computed(() => permissions.hasPermission('system:org:create'));
const canUpdate = computed(() => permissions.hasPermission('system:org:update'));
const canDelete = computed(() => permissions.hasPermission('system:org:delete'));

const organizationRows = computed<OrganizationRow[]>(() => flattenOrganizations(organizations.value));

const filteredOrganizationRows = computed<OrganizationRow[]>(() => {
  const keyword = search.value.trim().toLowerCase();
  if (keyword.length === 0) {
    return organizationRows.value;
  }
  return organizationRows.value.filter((organization) => organization.name.toLowerCase().includes(keyword));
});

const parentOptions = computed<OrganizationRow[]>(() => {
  if (editingOrganizationId.value === null) {
    return organizationRows.value;
  }
  const excludedIds = new Set(collectDescendantIds(editingOrganizationId.value));
  return organizationRows.value.filter((organization) => !excludedIds.has(organization.id));
});

function flattenOrganizations(nodes: OrgTreeResponse[], depth = 0): OrganizationRow[] {
  return nodes.flatMap((organization) => [
    { ...organization, depth },
    ...flattenOrganizations(organization.children, depth + 1),
  ]);
}

function collectDescendantIds(organizationId: string): string[] {
  const organization = organizationRows.value.find((item) => item.id === organizationId);
  if (organization === undefined) {
    return [organizationId];
  }
  return [
    organizationId,
    ...organization.children.flatMap((child) => collectDescendantIds(child.id)),
  ];
}

function organizationRow(row: OrgTreeResponse): OrganizationRow {
  return row as OrganizationRow;
}

function nullIfEmpty(value: string): string | null {
  return value.trim().length > 0 ? value.trim() : null;
}

async function refreshOrganizations() {
  loading.value = true;
  pageError.value = null;

  try {
    organizations.value = await loadOrganizations();
  } catch (error) {
    pageError.value = error instanceof Error ? error.message : '无法加载组织树';
  } finally {
    loading.value = false;
  }
}

function openCreateForm() {
  formMode.value = 'create';
  editingOrganizationId.value = null;
  organizationForm.name = '';
  organizationForm.parentId = organizationRows.value[0]?.id ?? null;
  organizationForm.sort = organizationRows.value.length + 1;
  organizationForm.status = 1;
  organizationForm.remark = '';
  organizationError.value = null;
  formOpen.value = true;
}

function openEditForm(organization: OrgTreeResponse) {
  formMode.value = 'edit';
  editingOrganizationId.value = organization.id;
  organizationForm.name = organization.name;
  organizationForm.parentId = organization.parentId;
  organizationForm.sort = organization.sort;
  organizationForm.status = organization.status;
  organizationForm.remark = '';
  organizationError.value = null;
  formOpen.value = true;
}

async function submitOrganizationForm() {
  organizationError.value = null;

  if (organizationForm.name.trim().length === 0) {
    organizationError.value = '组织名称不能为空';
    return;
  }
  if (organizationForm.parentId === null || organizationForm.parentId.length === 0) {
    organizationError.value = '请选择父级组织';
    return;
  }

  const request: OrgCreateRequest | OrgUpdateRequest = {
    name: organizationForm.name.trim(),
    parentId: organizationForm.parentId,
    sort: organizationForm.sort,
    status: organizationForm.status,
    remark: nullIfEmpty(organizationForm.remark),
  };

  saving.value = true;
  try {
    if (formMode.value === 'create') {
      await createOrganization(request);
    } else if (editingOrganizationId.value !== null) {
      await updateOrganization(editingOrganizationId.value, request);
    } else {
      organizationError.value = '组织 ID 缺失';
      return;
    }
    formOpen.value = false;
    await refreshOrganizations();
  } catch (error) {
    organizationError.value = error instanceof Error ? error.message : '无法保存组织';
  } finally {
    saving.value = false;
  }
}

function openDeleteConfirm(organization: OrgTreeResponse) {
  deletingOrganization.value = organization;
  confirmOpen.value = true;
}

async function deleteConfirmedOrganization() {
  if (deletingOrganization.value === null) {
    return;
  }

  const organization = deletingOrganization.value;
  confirmOpen.value = false;

  try {
    await deleteOrganization(organization.id);
    await refreshOrganizations();
  } catch (error) {
    organizationError.value = error instanceof Error ? error.message : '无法删除组织';
  }
}

onMounted(() => {
  void refreshOrganizations();
});
</script>

<template>
  <div class="mx-auto max-w-7xl">
    <PageHeader
      title="组织管理"
      description="维护组织层级、组织状态和用户归属结构。"
    >
      <template #action>
        <Button
          v-if="canCreate"
          type="button"
          data-testid="create-org"
          @click="openCreateForm"
        >创建组织</Button>
      </template>
    </PageHeader>

    <p
      v-if="pageError"
      data-testid="org-error"
      role="alert"
      class="mb-4 rounded-[var(--radius-control)] border border-[var(--color-danger)] bg-[var(--color-danger-subtle)] px-4 py-3 text-sm text-[var(--color-danger)]"
    >{{ pageError }}</p>

    <p
      v-if="organizationError"
      data-testid="org-error"
      role="alert"
      class="mb-4 rounded-[var(--radius-control)] border border-[var(--color-danger)] bg-[var(--color-danger-subtle)] px-4 py-3 text-sm text-[var(--color-danger)]"
    >{{ organizationError }}</p>

    <DataToolbar
      v-model:search="search"
      :loading="loading"
      placeholder="搜索组织名称"
    />

    <div class="overflow-hidden rounded-[var(--radius-card)] border border-border-default bg-surface-raised shadow-[var(--shadow-card)]">
      <div class="border-b border-border-default bg-surface-subtle px-4 py-3">
        <div class="grid grid-cols-[minmax(240px,1.6fr)_minmax(180px,1fr)_100px_180px] gap-4 text-sm font-medium text-text-secondary">
          <span>组织名称</span>
          <span>路径</span>
          <span>状态</span>
          <span class="text-right">操作</span>
        </div>
      </div>

      <div
        v-for="organization in filteredOrganizationRows"
        :key="organization.id"
        :data-testid="`org-row-${organization.id}`"
        :data-depth="organization.depth"
        class="grid grid-cols-[minmax(240px,1.6fr)_minmax(180px,1fr)_100px_180px] items-center gap-4 border-b border-border-default px-4 py-3 last:border-b-0 hover:bg-surface-subtle/60"
      >
        <span
          class="block truncate text-sm font-medium text-text-primary"
          :style="{ paddingLeft: `${organization.depth * 20}px` }"
        >{{ organization.name }}</span>
        <span class="truncate text-xs text-text-tertiary">{{ organization.path }}</span>
        <StatusBadge :status="organization.status" />
        <div class="flex justify-end gap-2">
          <Button
            v-if="canUpdate"
            type="button"
            variant="outline"
            :data-testid="`edit-org-${organization.id}`"
            @click="openEditForm(organizationRow(organization))"
          >编辑</Button>
          <Button
            v-if="canDelete"
            type="button"
            variant="ghost"
            class="text-[var(--color-danger)]"
            :data-testid="`delete-org-${organization.id}`"
            @click="openDeleteConfirm(organizationRow(organization))"
          >删除</Button>
        </div>
      </div>

      <div v-if="!loading && filteredOrganizationRows.length === 0" class="px-4 py-12 text-center">
        <p class="text-sm text-text-secondary">暂无组织</p>
      </div>

      <div v-if="loading" class="px-4 py-12 text-center">
        <p class="text-sm text-text-secondary">加载中…</p>
      </div>
    </div>

    <FormDrawer
      v-model:open="formOpen"
      :title="formMode === 'create' ? '创建组织' : '编辑组织'"
      :saving="saving"
      form-test-id="org-form"
      @close="formOpen = false"
      @submit="submitOrganizationForm"
    >
      <div class="space-y-4">
        <p
          v-if="organizationError && formOpen"
          data-testid="org-error"
          role="alert"
          class="rounded-[var(--radius-control)] border border-[var(--color-danger)] bg-[var(--color-danger-subtle)] px-4 py-3 text-sm text-[var(--color-danger)]"
        >{{ organizationError }}</p>

        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">组织名称</span>
          <Input
            v-model="organizationForm.name"
            data-testid="org-name"
            required
            placeholder="请输入组织名称"
          />
        </label>

        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">父级组织</span>
          <select
            v-model="organizationForm.parentId"
            data-testid="org-parent"
            required
            class="h-9 w-full rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 text-sm text-text-primary outline-none focus:ring-2 focus:ring-[var(--color-border-focus)]"
          >
            <option value="" disabled>请选择父级组织</option>
            <option v-for="parent in parentOptions" :key="parent.id" :value="parent.id">
              {{ parent.name }}
            </option>
          </select>
        </label>

        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">排序</span>
          <input
            v-model.number="organizationForm.sort"
            type="number"
            class="h-9 w-full rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 text-sm text-text-primary outline-none focus:ring-2 focus:ring-[var(--color-border-focus)]"
          >
        </label>

        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">状态</span>
          <select
            v-model="organizationForm.status"
            class="h-9 w-full rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 text-sm text-text-primary outline-none focus:ring-2 focus:ring-[var(--color-border-focus)]"
          >
            <option :value="1">启用</option>
            <option :value="0">禁用</option>
          </select>
        </label>

        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">备注</span>
          <Input v-model="organizationForm.remark" placeholder="选填" />
        </label>
      </div>
    </FormDrawer>

    <ConfirmDialog
      v-model:open="confirmOpen"
      title="删除组织"
      :description="`确定删除 ${deletingOrganization?.name || ''} 吗？`"
      confirm-text="删除"
      danger
      @confirm="deleteConfirmedOrganization"
      @cancel="confirmOpen = false"
    />
  </div>
</template>
