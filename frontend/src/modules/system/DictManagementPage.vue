<script setup lang="ts">
import { computed, onMounted, reactive, ref } from 'vue';
import {
  createDictItem,
  createDictType,
  deleteDictItem,
  deleteDictType,
  loadDictItems,
  loadDictTypes,
  updateDictItem,
  updateDictType,
} from '@/api/system/dict';
import type {
  DictItemCreateRequest,
  DictItemResponse,
  DictItemUpdateRequest,
  DictTypeCreateRequest,
  DictTypeResponse,
  DictTypeUpdateRequest,
} from '@/api/system/types';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import ConfirmDialog from '@/components/business/ConfirmDialog.vue';
import DataTable from '@/components/business/DataTable.vue';
import DataToolbar from '@/components/business/DataToolbar.vue';
import FormDrawer from '@/components/business/FormDrawer.vue';
import PageHeader from '@/components/business/PageHeader.vue';
import PaginationBar from '@/components/business/PaginationBar.vue';
import StateMessage from '@/components/business/StateMessage.vue';
import StatusBadge from '@/components/business/StatusBadge.vue';
import { useToast } from '@/lib/toast';
import { usePermissionStore } from '@/stores/permission-store';

const DICT_TYPE_CODE_PATTERN = /^[a-z][a-z0-9-]{1,63}$/;
const DICT_ITEM_VALUE_PATTERN = /^[A-Za-z0-9_-]{1,64}$/;

interface DictTypeFormState {
  code: string;
  name: string;
  status: number;
  remark: string;
}

interface DictItemFormState {
  label: string;
  value: string;
  sort: number;
  status: number;
  remark: string;
}

const permissions = usePermissionStore();
const toast = useToast();

const types = ref<DictTypeResponse[]>([]);
const typeLoading = ref(false);
const typeError = ref<string | null>(null);
const typePage = ref(1);
const typeSize = ref(20);
const typeTotal = ref(0);
const typeSearchKeyword = ref('');
const typeStatusFilter = ref<number | null>(null);

const selectedType = ref<DictTypeResponse | null>(null);
const items = ref<DictItemResponse[]>([]);
const itemLoading = ref(false);
const itemError = ref<string | null>(null);
const itemPage = ref(1);
const itemSize = ref(20);
const itemTotal = ref(0);
const itemSearchKeyword = ref('');
const itemStatusFilter = ref<number | null>(null);

let typeRequestGeneration = 0;
let itemRequestGeneration = 0;

const typeFormOpen = ref(false);
const typeFormMode = ref<'create' | 'edit'>('create');
const editingTypeId = ref<string | null>(null);
const typeSaving = ref(false);
const typeFormError = ref<string | null>(null);

const itemFormOpen = ref(false);
const itemFormMode = ref<'create' | 'edit'>('create');
const editingItemId = ref<string | null>(null);
const itemSaving = ref(false);
const itemFormError = ref<string | null>(null);

const confirmOpen = ref(false);
const confirmScope = ref<'type' | 'item'>('type');
const deletingType = ref<DictTypeResponse | null>(null);
const deletingItem = ref<DictItemResponse | null>(null);

const typeForm = reactive<DictTypeFormState>({
  code: '',
  name: '',
  status: 1,
  remark: '',
});

const itemForm = reactive<DictItemFormState>({
  label: '',
  value: '',
  sort: 0,
  status: 1,
  remark: '',
});

const typeColumns = [
  { key: 'code', label: '编码' },
  { key: 'name', label: '名称' },
  { key: 'itemCount', label: '字典项数量' },
  { key: 'status', label: '状态' },
  { key: 'actions', label: '操作', align: 'right' as const },
];

const itemColumns = [
  { key: 'label', label: '标签' },
  { key: 'value', label: '值' },
  { key: 'sort', label: '排序' },
  { key: 'status', label: '状态' },
  { key: 'actions', label: '操作', align: 'right' as const },
];

const typeRows = computed<Record<string, unknown>[]>(() =>
  types.value.map((type) => ({ ...type })),
);
const itemRows = computed<Record<string, unknown>[]>(() =>
  items.value.map((item) => ({ ...item })),
);

const canCreateType = computed(() => permissions.hasPermission('system:dict:create'));
const canUpdateType = computed(() => permissions.hasPermission('system:dict:update'));
const canDeleteType = computed(() => permissions.hasPermission('system:dict:delete'));
const canCreateItem = computed(() => permissions.hasPermission('system:dict-item:create'));
const canUpdateItem = computed(() => permissions.hasPermission('system:dict-item:update'));
const canDeleteItem = computed(() => permissions.hasPermission('system:dict-item:delete'));

const confirmTitle = computed(() =>
  confirmScope.value === 'type' ? '删除字典类型' : '删除字典项',
);

const confirmDescription = computed(() => {
  if (confirmScope.value === 'type') {
    return `确定删除 ${deletingType.value?.name || deletingType.value?.code || '该字典类型'} 吗？删除后其字典项也会被删除。`;
  }
  return `确定删除 ${deletingItem.value?.label || deletingItem.value?.value || '该字典项'} 吗？`;
});

function typeRow(row: Record<string, unknown>): DictTypeResponse {
  return row as unknown as DictTypeResponse;
}

function itemRow(row: Record<string, unknown>): DictItemResponse {
  return row as unknown as DictItemResponse;
}

function requestError(error: unknown, fallback: string): string {
  return error instanceof Error ? error.message : fallback;
}

function nullIfEmpty(value: string): string | null {
  const normalized = value.trim();
  return normalized.length > 0 ? normalized : null;
}

async function refreshTypes(): Promise<void> {
  const requestGeneration = ++typeRequestGeneration;
  typeLoading.value = true;
  typeError.value = null;

  try {
    const result = await loadDictTypes({
      page: typePage.value,
      size: typeSize.value,
      ...(typeSearchKeyword.value.trim().length > 0
        ? { keyword: typeSearchKeyword.value.trim() }
        : {}),
      ...(typeStatusFilter.value === null ? {} : { status: typeStatusFilter.value }),
    });
    if (requestGeneration !== typeRequestGeneration) {
      return;
    }
    types.value = result.records;
    typeTotal.value = result.total;
    typePage.value = result.page;
    typeSize.value = result.size;
  } catch (error) {
    if (requestGeneration !== typeRequestGeneration) {
      return;
    }
    types.value = [];
    typeTotal.value = 0;
    typeError.value = requestError(error, '无法加载字典类型列表');
  } finally {
    if (requestGeneration === typeRequestGeneration) {
      typeLoading.value = false;
    }
  }
}

async function refreshItems(): Promise<void> {
  if (selectedType.value === null) {
    return;
  }

  const requestGeneration = ++itemRequestGeneration;
  itemLoading.value = true;
  itemError.value = null;

  try {
    const result = await loadDictItems(
      selectedType.value.id,
      {
        page: itemPage.value,
        size: itemSize.value,
        ...(itemSearchKeyword.value.trim().length > 0
          ? { keyword: itemSearchKeyword.value.trim() }
          : {}),
        ...(itemStatusFilter.value === null ? {} : { status: itemStatusFilter.value }),
      },
    );
    if (requestGeneration !== itemRequestGeneration) {
      return;
    }
    items.value = result.records;
    itemTotal.value = result.total;
    itemPage.value = result.page;
    itemSize.value = result.size;
  } catch (error) {
    if (requestGeneration !== itemRequestGeneration) {
      return;
    }
    items.value = [];
    itemTotal.value = 0;
    itemError.value = requestError(error, '无法加载字典项列表');
  } finally {
    if (requestGeneration === itemRequestGeneration) {
      itemLoading.value = false;
    }
  }
}

function applyTypeSearch(): void {
  typePage.value = 1;
  void refreshTypes();
}

function applyTypeStatusFilter(): void {
  typePage.value = 1;
  void refreshTypes();
}

function applyItemSearch(): void {
  itemPage.value = 1;
  void refreshItems();
}

function applyItemStatusFilter(): void {
  itemPage.value = 1;
  void refreshItems();
}

function selectType(type: DictTypeResponse): void {
  selectedType.value = type;
  items.value = [];
  itemTotal.value = 0;
  itemPage.value = 1;
  itemSearchKeyword.value = '';
  itemStatusFilter.value = null;
  itemError.value = null;
  void refreshItems();
}

function openCreateType(): void {
  typeFormMode.value = 'create';
  editingTypeId.value = null;
  typeForm.code = '';
  typeForm.name = '';
  typeForm.status = 1;
  typeForm.remark = '';
  typeFormError.value = null;
  typeFormOpen.value = true;
}

function openEditType(type: DictTypeResponse): void {
  typeFormMode.value = 'edit';
  editingTypeId.value = type.id;
  typeForm.code = type.code;
  typeForm.name = type.name;
  typeForm.status = type.status;
  typeForm.remark = type.remark ?? '';
  typeFormError.value = null;
  typeFormOpen.value = true;
}

async function submitTypeForm(): Promise<void> {
  typeFormError.value = null;

  const code = typeForm.code.trim();
  const name = typeForm.name.trim();

  if (!DICT_TYPE_CODE_PATTERN.test(code)) {
    typeFormError.value = '字典编码必须以小写字母开头，仅包含小写字母、数字或连字符，长度为 2-64';
    return;
  }
  if (name.length === 0) {
    typeFormError.value = '字典名称不能为空';
    return;
  }

  typeSaving.value = true;
  try {
    if (typeFormMode.value === 'create') {
      const request: DictTypeCreateRequest = {
        code,
        name,
        status: typeForm.status,
        remark: nullIfEmpty(typeForm.remark),
      };
      await createDictType(request);
      toast.success('字典类型已创建');
    } else {
      if (editingTypeId.value === null) {
        typeFormError.value = '字典类型 ID 缺失';
        return;
      }

      const request: DictTypeUpdateRequest = {
        code,
        name,
        status: typeForm.status,
        remark: nullIfEmpty(typeForm.remark),
      };
      const updatedType = await updateDictType(editingTypeId.value, request);
      if (selectedType.value?.id === updatedType.id) {
        selectedType.value = updatedType;
      }
      toast.success('字典类型已更新');
    }

    typeFormOpen.value = false;
    await refreshTypes();
  } catch (error) {
    typeFormError.value = requestError(
      error,
      typeFormMode.value === 'create' ? '无法创建字典类型' : '无法更新字典类型',
    );
  } finally {
    typeSaving.value = false;
  }
}

function openCreateItem(): void {
  if (selectedType.value === null) {
    itemFormError.value = '请先选择字典类型';
    return;
  }

  itemFormMode.value = 'create';
  editingItemId.value = null;
  itemForm.label = '';
  itemForm.value = '';
  itemForm.sort = 0;
  itemForm.status = 1;
  itemForm.remark = '';
  itemFormError.value = null;
  itemFormOpen.value = true;
}

function openEditItem(item: DictItemResponse): void {
  itemFormMode.value = 'edit';
  editingItemId.value = item.id;
  itemForm.label = item.label;
  itemForm.value = item.value;
  itemForm.sort = item.sort;
  itemForm.status = item.status;
  itemForm.remark = item.remark ?? '';
  itemFormError.value = null;
  itemFormOpen.value = true;
}

async function submitItemForm(): Promise<void> {
  itemFormError.value = null;

  if (selectedType.value === null) {
    itemFormError.value = '请先选择字典类型';
    return;
  }

  const label = itemForm.label.trim();
  const value = itemForm.value.trim();

  if (label.length === 0) {
    itemFormError.value = '字典项标签不能为空';
    return;
  }
  if (value.length === 0) {
    itemFormError.value = '字典项值不能为空';
    return;
  }
  if (!DICT_ITEM_VALUE_PATTERN.test(value)) {
    itemFormError.value = '字典项值仅支持 1-64 位英文字母、数字、下划线或连字符';
    return;
  }
  if (!Number.isInteger(itemForm.sort)) {
    itemFormError.value = '字典项排序必须为整数';
    return;
  }

  itemSaving.value = true;
  try {
    if (itemFormMode.value === 'create') {
      const request: DictItemCreateRequest = {
        label,
        value,
        sort: itemForm.sort,
        status: itemForm.status,
        remark: nullIfEmpty(itemForm.remark),
      };
      await createDictItem(selectedType.value.id, request);
      toast.success('字典项已创建');
    } else {
      if (editingItemId.value === null) {
        itemFormError.value = '字典项 ID 缺失';
        return;
      }

      const request: DictItemUpdateRequest = {
        label,
        value,
        sort: itemForm.sort,
        status: itemForm.status,
        remark: nullIfEmpty(itemForm.remark),
      };
      await updateDictItem(selectedType.value.id, editingItemId.value, request);
      toast.success('字典项已更新');
    }

    itemFormOpen.value = false;
    await refreshItems();
  } catch (error) {
    itemFormError.value = requestError(
      error,
      itemFormMode.value === 'create' ? '无法创建字典项' : '无法更新字典项',
    );
  } finally {
    itemSaving.value = false;
  }
}

function openDeleteTypeConfirm(type: DictTypeResponse): void {
  confirmScope.value = 'type';
  deletingType.value = type;
  deletingItem.value = null;
  confirmOpen.value = true;
}

function openDeleteItemConfirm(item: DictItemResponse): void {
  confirmScope.value = 'item';
  deletingItem.value = item;
  deletingType.value = null;
  confirmOpen.value = true;
}

async function confirmDelete(): Promise<void> {
  confirmOpen.value = false;

  try {
    if (confirmScope.value === 'type') {
      if (deletingType.value === null) {
        typeError.value = '字典类型 ID 缺失';
        return;
      }

      const typeId = deletingType.value.id;
      await deleteDictType(typeId);
      if (selectedType.value?.id === typeId) {
        selectedType.value = null;
        items.value = [];
        itemTotal.value = 0;
        itemPage.value = 1;
        itemSearchKeyword.value = '';
        itemStatusFilter.value = null;
      }
      toast.success('字典类型已删除');
      await refreshTypes();
      return;
    }

    if (deletingItem.value === null || selectedType.value === null) {
      itemError.value = '字典项 ID 或所属字典类型缺失';
      return;
    }

    await deleteDictItem(selectedType.value.id, deletingItem.value.id);
    toast.success('字典项已删除');
    await refreshItems();
  } catch (error) {
    if (confirmScope.value === 'type') {
      typeError.value = requestError(error, '无法删除字典类型');
    } else {
      itemError.value = requestError(error, '无法删除字典项');
    }
  }
}

onMounted(() => {
  void refreshTypes();
});
</script>

<template>
  <div class="mx-auto max-w-7xl">
    <PageHeader
      title="字典管理"
      description="维护全局字典类型、字典项和选项状态。"
    >
      <template #action>
        <Button
          v-if="canCreateType"
          type="button"
          data-testid="create-type"
          @click="openCreateType"
        >创建字典类型</Button>
      </template>
    </PageHeader>

    <div class="grid items-start gap-6 xl:grid-cols-[minmax(0,1fr)_minmax(0,1.35fr)]">
      <section aria-labelledby="dict-type-section-title">
        <div class="mb-4 flex items-center justify-between gap-3">
          <div>
            <h2
              id="dict-type-section-title"
              class="text-base font-semibold text-text-primary"
            >字典类型</h2>
            <p class="mt-1 text-sm text-text-secondary">共 {{ typeTotal }} 个类型</p>
          </div>
        </div>

        <DataToolbar
          v-model:search="typeSearchKeyword"
          :loading="typeLoading"
          placeholder="搜索字典编码或名称"
          @search="applyTypeSearch"
        >
          <template #filters>
            <select
              v-model="typeStatusFilter"
              data-testid="type-status-filter"
              aria-label="字典类型状态"
              class="h-9 rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 text-sm text-text-primary outline-none focus:ring-2 focus:ring-[var(--color-border-focus)]"
              @change="applyTypeStatusFilter"
            >
              <option :value="null">全部状态</option>
              <option :value="1">启用</option>
              <option :value="0">禁用</option>
            </select>
          </template>
        </DataToolbar>

        <StateMessage
          v-if="typeError"
          state="error"
          :message="typeError"
        />
        <DataTable
          v-else
          :columns="typeColumns"
          :rows="typeRows"
          :loading="typeLoading"
          empty="暂无字典类型"
          caption="全局字典类型列表"
        >
          <template #cell-code="{ row }">
            <Button
              type="button"
              variant="ghost"
              :data-testid="`select-type-${row.id}`"
              :aria-current="selectedType?.id === row.id ? 'true' : undefined"
              @click="selectType(typeRow(row))"
            >
              <span class="font-mono text-xs text-text-primary">{{ row.code }}</span>
            </Button>
          </template>
          <template #cell-name="{ row }">
            <span class="font-medium">{{ row.name }}</span>
          </template>
          <template #cell-itemCount="{ value }">
            <span>{{ value }}</span>
          </template>
          <template #cell-status="{ row }">
            <StatusBadge :status="Number(row.status)" />
          </template>
          <template #cell-actions="{ row }">
            <div class="flex justify-end gap-2">
              <Button
                v-if="canUpdateType"
                type="button"
                variant="outline"
                :data-testid="`edit-type-${row.id}`"
                @click="openEditType(typeRow(row))"
              >编辑</Button>
              <Button
                v-if="canDeleteType"
                type="button"
                variant="ghost"
                class="text-[var(--color-danger)]"
                :data-testid="`delete-type-${row.id}`"
                @click="openDeleteTypeConfirm(typeRow(row))"
              >删除</Button>
            </div>
          </template>
        </DataTable>

        <PaginationBar
          v-model:page="typePage"
          :size="typeSize"
          :total="typeTotal"
          @update:page="refreshTypes"
        />
      </section>

      <section aria-labelledby="dict-item-section-title">
        <div class="mb-4 flex items-start justify-between gap-3">
          <div class="min-w-0">
            <h2
              id="dict-item-section-title"
              class="text-base font-semibold text-text-primary"
            >字典项</h2>
            <p
              v-if="selectedType"
              class="mt-1 truncate text-sm text-text-secondary"
            >{{ selectedType.name }} · {{ selectedType.code }}</p>
            <p
              v-else
              class="mt-1 text-sm text-text-secondary"
            >请选择一个字典类型查看其字典项</p>
          </div>
        </div>

        <DataToolbar
          v-model:search="itemSearchKeyword"
          :loading="itemLoading"
          placeholder="搜索字典项标签或值"
          @search="applyItemSearch"
        >
          <template #filters>
            <select
              v-model="itemStatusFilter"
              data-testid="item-status-filter"
              aria-label="字典项状态"
              :disabled="selectedType === null"
              class="h-9 rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 text-sm text-text-primary outline-none focus:ring-2 focus:ring-[var(--color-border-focus)] disabled:cursor-not-allowed disabled:bg-surface-subtle disabled:text-text-tertiary"
              @change="applyItemStatusFilter"
            >
              <option :value="null">全部状态</option>
              <option :value="1">启用</option>
              <option :value="0">禁用</option>
            </select>
          </template>
          <template #action>
            <Button
              v-if="selectedType !== null && canCreateItem"
              type="button"
              data-testid="create-item"
              @click="openCreateItem"
            >创建字典项</Button>
          </template>
        </DataToolbar>

        <StateMessage
          v-if="selectedType === null"
          state="empty"
          message="请先选择字典类型"
        />
        <StateMessage
          v-else-if="itemError"
          state="error"
          :message="itemError"
        />
        <DataTable
          v-else
          :columns="itemColumns"
          :rows="itemRows"
          :loading="itemLoading"
          empty="暂无字典项"
          caption="选中字典类型的字典项列表"
        >
          <template #cell-label="{ row }">
            <span class="font-medium">{{ row.label }}</span>
          </template>
          <template #cell-value="{ value }">
            <span class="font-mono text-xs text-text-primary">{{ value }}</span>
          </template>
          <template #cell-sort="{ value }">
            <span>{{ value }}</span>
          </template>
          <template #cell-status="{ row }">
            <StatusBadge :status="Number(row.status)" />
          </template>
          <template #cell-actions="{ row }">
            <div class="flex justify-end gap-2">
              <Button
                v-if="canUpdateItem"
                type="button"
                variant="outline"
                :data-testid="`edit-item-${row.id}`"
                @click="openEditItem(itemRow(row))"
              >编辑</Button>
              <Button
                v-if="canDeleteItem"
                type="button"
                variant="ghost"
                class="text-[var(--color-danger)]"
                :data-testid="`delete-item-${row.id}`"
                @click="openDeleteItemConfirm(itemRow(row))"
              >删除</Button>
            </div>
          </template>
        </DataTable>

        <PaginationBar
          v-if="selectedType !== null"
          v-model:page="itemPage"
          :size="itemSize"
          :total="itemTotal"
          @update:page="refreshItems"
        />
      </section>
    </div>

    <FormDrawer
      v-model:open="typeFormOpen"
      :title="typeFormMode === 'create' ? '创建字典类型' : '编辑字典类型'"
      :saving="typeSaving"
      form-test-id="type-form"
      @close="typeFormOpen = false"
      @submit="submitTypeForm"
    >
      <div class="space-y-4">
        <p
          v-if="typeFormError"
          data-testid="type-form-error"
          role="alert"
          class="rounded-[var(--radius-control)] border border-[var(--color-danger)] bg-[var(--color-danger-subtle)] px-4 py-3 text-sm text-[var(--color-danger)]"
        >{{ typeFormError }}</p>

        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">字典编码</span>
          <Input
            v-model="typeForm.code"
            data-testid="type-code"
            required
            placeholder="例如 user-status"
          />
        </label>

        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">字典名称</span>
          <Input
            v-model="typeForm.name"
            data-testid="type-name"
            required
            placeholder="请输入字典名称"
          />
        </label>

        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">状态</span>
          <select
            v-model="typeForm.status"
            data-testid="type-status"
            class="h-9 w-full rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 text-sm text-text-primary outline-none focus:ring-2 focus:ring-[var(--color-border-focus)]"
          >
            <option :value="1">启用</option>
            <option :value="0">禁用</option>
          </select>
        </label>

        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">备注</span>
          <Input
            v-model="typeForm.remark"
            data-testid="type-remark"
            placeholder="选填"
          />
        </label>
      </div>
    </FormDrawer>

    <FormDrawer
      v-model:open="itemFormOpen"
      :title="itemFormMode === 'create' ? '创建字典项' : '编辑字典项'"
      :saving="itemSaving"
      form-test-id="item-form"
      @close="itemFormOpen = false"
      @submit="submitItemForm"
    >
      <div class="space-y-4">
        <p
          v-if="itemFormError"
          data-testid="item-form-error"
          role="alert"
          class="rounded-[var(--radius-control)] border border-[var(--color-danger)] bg-[var(--color-danger-subtle)] px-4 py-3 text-sm text-[var(--color-danger)]"
        >{{ itemFormError }}</p>

        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">标签</span>
          <Input
            v-model="itemForm.label"
            data-testid="item-label"
            required
            placeholder="请输入字典项标签"
          />
        </label>

        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">值</span>
          <Input
            v-model="itemForm.value"
            data-testid="item-value"
            required
            placeholder="请输入字典项值"
          />
        </label>

        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">排序</span>
          <input
            v-model.number="itemForm.sort"
            data-testid="item-sort"
            type="number"
            step="1"
            required
            class="h-9 w-full rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 text-sm text-text-primary outline-none focus:ring-2 focus:ring-[var(--color-border-focus)]"
          >
        </label>

        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">状态</span>
          <select
            v-model="itemForm.status"
            data-testid="item-status"
            class="h-9 w-full rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 text-sm text-text-primary outline-none focus:ring-2 focus:ring-[var(--color-border-focus)]"
          >
            <option :value="1">启用</option>
            <option :value="0">禁用</option>
          </select>
        </label>

        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">备注</span>
          <Input
            v-model="itemForm.remark"
            data-testid="item-remark"
            placeholder="选填"
          />
        </label>
      </div>
    </FormDrawer>

    <ConfirmDialog
      v-model:open="confirmOpen"
      :title="confirmTitle"
      :description="confirmDescription"
      confirm-text="删除"
      danger
      @cancel="confirmOpen = false"
      @confirm="confirmDelete"
    />
  </div>
</template>
