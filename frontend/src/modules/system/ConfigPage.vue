<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { loadConfigs, updateConfigs } from '@/api/system/config';
import type { ConfigResponse } from '@/api/system/types';
import { Button } from '@/components/ui/button';
import { Input } from '@/components/ui/input';
import ConfirmDialog from '@/components/business/ConfirmDialog.vue';
import DataTable from '@/components/business/DataTable.vue';
import DataToolbar from '@/components/business/DataToolbar.vue';
import FormDrawer from '@/components/business/FormDrawer.vue';
import PageHeader from '@/components/business/PageHeader.vue';
import StateMessage from '@/components/business/StateMessage.vue';
import { usePermissionStore } from '@/stores/permission-store';

const EDITABLE_CONFIG_KEYS = new Set(['site.name', 'system.default-home']);

const permissions = usePermissionStore();

const configs = ref<ConfigResponse[]>([]);
const loading = ref(false);
const saving = ref(false);
const pageError = ref<string | null>(null);
const formError = ref<string | null>(null);

const search = ref('');
const drawerOpen = ref(false);
const discardOpen = ref(false);
const editingConfig = ref<ConfigResponse | null>(null);
const formValue = ref('');

const columns = [
  { key: 'configName', label: '配置名称' },
  { key: 'configKey', label: '配置键' },
  { key: 'configValue', label: '配置值' },
  { key: 'description', label: '说明' },
  { key: 'actions', label: '操作', align: 'right' as const },
];

const canUpdate = computed(() => permissions.hasPermission('system:config:update'));

const filteredConfigs = computed<ConfigResponse[]>(() => {
  const keyword = search.value.trim().toLowerCase();
  if (keyword.length === 0) {
    return configs.value;
  }

  return configs.value.filter((config) => {
    const content = [
      config.configName,
      config.configKey,
      config.configValue,
      config.description ?? '',
    ].join(' ').toLowerCase();
    return content.includes(keyword);
  });
});

const visibleRows = computed<Record<string, unknown>[]>(() =>
  filteredConfigs.value.map((config) => ({ ...config })),
);

const isDirty = computed(() =>
  Boolean(editingConfig.value && formValue.value !== editingConfig.value.configValue),
);

function isEditable(config: ConfigResponse): boolean {
  return EDITABLE_CONFIG_KEYS.has(config.configKey);
}

function configRow(row: Record<string, unknown>): ConfigResponse {
  return row as unknown as ConfigResponse;
}

async function refreshConfigs() {
  loading.value = true;
  pageError.value = null;

  try {
    configs.value = await loadConfigs();
  } catch (error) {
    pageError.value = error instanceof Error ? error.message : '系统配置加载失败';
  } finally {
    loading.value = false;
  }
}

function openEditDrawer(config: ConfigResponse) {
  if (!canUpdate.value || !isEditable(config)) {
    return;
  }

  editingConfig.value = config;
  formValue.value = config.configValue;
  formError.value = null;
  drawerOpen.value = true;
}

function requestCloseDrawer() {
  if (isDirty.value) {
    discardOpen.value = true;
    return;
  }

  closeDrawer();
}

function closeDrawer() {
  drawerOpen.value = false;
  discardOpen.value = false;
  editingConfig.value = null;
  formValue.value = '';
  formError.value = null;
}

async function saveConfig() {
  const config = editingConfig.value;
  if (!config || !canUpdate.value || !isEditable(config)) {
    return;
  }

  saving.value = true;
  formError.value = null;

  try {
    await updateConfigs([{ configKey: config.configKey, configValue: formValue.value }]);
    drawerOpen.value = false;
    editingConfig.value = null;
    formValue.value = '';
    await refreshConfigs();
  } catch (error) {
    formError.value = error instanceof Error ? error.message : '系统配置更新失败';
  } finally {
    saving.value = false;
  }
}

onMounted(refreshConfigs);
</script>

<template>
  <section class="space-y-6">
    <PageHeader
      title="系统配置"
      description="维护站点展示与系统行为配置"
    />

    <DataToolbar
      v-model:search="search"
      :loading="loading"
      placeholder="搜索配置名称、键、值或说明"
    />

    <StateMessage
      v-if="pageError"
      state="error"
      :message="pageError"
    />

    <DataTable
      :columns="columns"
      :rows="visibleRows"
      :loading="loading"
      empty="暂无系统配置"
    >
      <template #cell-configValue="{ row }">
        <code class="rounded bg-surface-subtle px-2 py-1 text-xs text-text-primary">
          {{ configRow(row).configValue }}
        </code>
      </template>

      <template #cell-actions="{ row }">
        <Button
          v-if="canUpdate && isEditable(configRow(row))"
          type="button"
          variant="outline"
          :data-testid="`edit-config-${configRow(row).id}`"
          @click="openEditDrawer(configRow(row))"
        >
          编辑
        </Button>
      </template>
    </DataTable>

    <FormDrawer
      :open="drawerOpen"
      title="编辑系统配置"
      :saving="saving"
      form-test-id="config-form"
      @close="requestCloseDrawer"
      @submit="saveConfig"
    >
      <div class="space-y-5">
        <div>
          <label class="mb-2 block text-sm font-medium text-text-secondary">配置键</label>
          <p
            data-testid="config-key"
            class="rounded-[var(--radius-control)] border border-border-default bg-surface-subtle px-3 py-2 font-mono text-sm text-text-primary"
          >
            {{ editingConfig?.configKey }}
          </p>
        </div>

        <div>
          <label class="mb-2 block text-sm font-medium text-text-secondary" for="config-value">
            配置值
          </label>
          <Input
            id="config-value"
            v-model="formValue"
            data-testid="config-value"
            required
          />
        </div>

        <p
          v-if="formError"
          data-testid="config-error"
          role="alert"
          class="rounded-[var(--radius-control)] border border-[var(--color-danger)] bg-[var(--color-danger-subtle)] px-3 py-2 text-sm text-[var(--color-danger)]"
        >
          {{ formError }}
        </p>
      </div>
    </FormDrawer>

    <ConfirmDialog
      :open="discardOpen"
      title="放弃未保存的修改？"
      description="当前配置值尚未保存，确认放弃后将恢复原值。"
      confirm-text="放弃修改"
      danger
      @cancel="discardOpen = false"
      @confirm="closeDrawer"
    />
  </section>
</template>
