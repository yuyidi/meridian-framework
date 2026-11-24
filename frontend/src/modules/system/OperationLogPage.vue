<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { loadOperationLogs } from '@/api/system/log';
import type { OperationLogPageRequest, OperationLogResponse, PageResult } from '@/api/system/types';
import { Button } from '@/components/ui/button';
import DataTable from '@/components/business/DataTable.vue';
import DataToolbar from '@/components/business/DataToolbar.vue';
import FormDrawer from '@/components/business/FormDrawer.vue';
import PageHeader from '@/components/business/PageHeader.vue';
import PaginationBar from '@/components/business/PaginationBar.vue';

const operationLogs = ref<OperationLogResponse[]>([]);
const total = ref(0);
const page = ref(1);
const size = ref(20);
const loading = ref(false);
const error = ref<string | null>(null);

const keyword = ref('');
const moduleFilter = ref('');
const actionFilter = ref('');
const traceIdFilter = ref('');
const startTime = ref('');
const endTime = ref('');

const selectedLog = ref<OperationLogResponse | null>(null);
const detailOpen = ref(false);

const columns = [
  { key: 'username', label: '用户' },
  { key: 'module', label: '模块' },
  { key: 'action', label: '动作' },
  { key: 'method', label: '方法' },
  { key: 'path', label: '路径' },
  { key: 'responseCode', label: '响应码' },
  { key: 'costMs', label: '耗时(ms)' },
  { key: 'operationAt', label: '操作时间' },
  { key: 'actions', label: '操作', align: 'right' as const },
];

const rows = computed<Record<string, unknown>[]>(() =>
  operationLogs.value.map((log) => ({ ...log })),
);


function operationLogRow(row: Record<string, unknown>): OperationLogResponse {
  return row as unknown as OperationLogResponse;
}

const detailRequestParams = computed(() => {
  const requestParams = selectedLog.value?.requestParams;
  if (!requestParams) {
    return '';
  }

  try {
    return JSON.stringify(JSON.parse(requestParams), null, 2);
  } catch {
    return requestParams;
  }
});

function hasValidDateRange(): boolean {
  if (!startTime.value || !endTime.value) {
    return true;
  }

  const start = new Date(startTime.value).getTime();
  const end = new Date(endTime.value).getTime();
  if (Number.isNaN(start) || Number.isNaN(end)) {
    error.value = '请输入有效的时间范围';
    return false;
  }

  if (start > end) {
    error.value = '开始时间不能晚于结束时间';
    return false;
  }

  return true;
}

function buildRequest(): OperationLogPageRequest {
  return {
    page: page.value,
    size: size.value,
    keyword: keyword.value.trim() || undefined,
    module: moduleFilter.value.trim() || undefined,
    action: actionFilter.value.trim() || undefined,
    traceId: traceIdFilter.value.trim() || undefined,
    startTime: startTime.value || undefined,
    endTime: endTime.value || undefined,
  };
}

async function refreshOperationLogs() {
  if (!hasValidDateRange()) {
    return;
  }

  loading.value = true;
  error.value = null;

  try {
    const resultPage: PageResult<OperationLogResponse> = await loadOperationLogs(buildRequest());
    operationLogs.value = resultPage.records;
    total.value = resultPage.total;
    page.value = resultPage.page;
    size.value = resultPage.size;
  } catch (requestError) {
    error.value = requestError instanceof Error ? requestError.message : '操作日志加载失败';
    operationLogs.value = [];
    total.value = 0;
  } finally {
    loading.value = false;
  }
}

function submitFilters() {
  page.value = 1;
  void refreshOperationLogs();
}

function changePage(nextPage: number) {
  page.value = nextPage;
  void refreshOperationLogs();
}

function openDetail(log: OperationLogResponse) {
  selectedLog.value = log;
  detailOpen.value = true;
}

function closeDetail() {
  detailOpen.value = false;
  selectedLog.value = null;
}

onMounted(refreshOperationLogs);
</script>

<template>
  <section class="space-y-6">
    <PageHeader
      title="操作日志"
      description="查看系统操作审计记录"
    />

    <DataToolbar
      v-model:search="keyword"
      :loading="loading"
      placeholder="搜索用户、模块、动作、路径或 Trace ID"
      @search="submitFilters"
    >
      <template #action>
        <input
          v-model="moduleFilter"
          data-testid="operation-module-filter"
          type="text"
          placeholder="模块"
          aria-label="模块"
          class="h-9 w-32 rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 text-sm text-text-primary outline-none focus:ring-2 focus:ring-[var(--color-border-focus)]"
        >

        <input
          v-model="actionFilter"
          data-testid="operation-action-filter"
          type="text"
          placeholder="动作"
          aria-label="动作"
          class="h-9 w-32 rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 text-sm text-text-primary outline-none focus:ring-2 focus:ring-[var(--color-border-focus)]"
        >

        <input
          v-model="traceIdFilter"
          data-testid="operation-trace-filter"
          type="text"
          placeholder="Trace ID"
          aria-label="Trace ID"
          class="h-9 w-40 rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 text-sm text-text-primary outline-none focus:ring-2 focus:ring-[var(--color-border-focus)]"
        >

        <input
          v-model="startTime"
          data-testid="operation-start-time"
          type="datetime-local"
          step="1"
          aria-label="开始时间"
          class="h-9 rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 text-sm text-text-primary outline-none focus:ring-2 focus:ring-[var(--color-border-focus)]"
        >

        <input
          v-model="endTime"
          data-testid="operation-end-time"
          type="datetime-local"
          step="1"
          aria-label="结束时间"
          class="h-9 rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 text-sm text-text-primary outline-none focus:ring-2 focus:ring-[var(--color-border-focus)]"
        >
      </template>
    </DataToolbar>

    <p
      v-if="error"
      data-testid="operation-log-error"
      role="alert"
      class="rounded-[var(--radius-control)] border border-[var(--color-danger)] bg-[var(--color-danger-subtle)] px-3 py-2 text-sm text-[var(--color-danger)]"
    >
      {{ error }}
    </p>

    <DataTable
      :columns="columns"
      :rows="rows"
      :loading="loading"
      empty="暂无操作日志"
    >
      <template #cell-actions="{ row }">
        <Button
          type="button"
          variant="outline"
          :data-testid="`operation-detail-${row.id}`"
          @click="openDetail(operationLogRow(row))"
        >
          详情
        </Button>
      </template>
    </DataTable>

    <PaginationBar
      :page="page"
      :size="size"
      :total="total"
      @update:page="changePage"
    />

    <FormDrawer
      :open="detailOpen"
      title="操作日志详情"
      form-test-id="operation-detail-form"
      @close="closeDetail"
    >
      <div class="space-y-5">
        <p data-testid="operation-detail-title" class="text-lg font-semibold text-text-primary">
          操作日志详情
        </p>

        <dl class="grid grid-cols-1 gap-4 sm:grid-cols-2">
          <div>
            <dt class="text-sm font-medium text-text-secondary">用户</dt>
            <dd class="mt-1 text-sm text-text-primary">{{ selectedLog?.username }}</dd>
          </div>
          <div>
            <dt class="text-sm font-medium text-text-secondary">模块</dt>
            <dd class="mt-1 text-sm text-text-primary">{{ selectedLog?.module }}</dd>
          </div>
          <div>
            <dt class="text-sm font-medium text-text-secondary">动作</dt>
            <dd class="mt-1 text-sm text-text-primary">{{ selectedLog?.action }}</dd>
          </div>
          <div>
            <dt class="text-sm font-medium text-text-secondary">方法</dt>
            <dd class="mt-1 text-sm text-text-primary">{{ selectedLog?.method }}</dd>
          </div>
          <div>
            <dt class="text-sm font-medium text-text-secondary">路径</dt>
            <dd class="mt-1 text-sm text-text-primary">{{ selectedLog?.path }}</dd>
          </div>
          <div>
            <dt class="text-sm font-medium text-text-secondary">响应码</dt>
            <dd class="mt-1 text-sm text-text-primary">{{ selectedLog?.responseCode }}</dd>
          </div>
        </dl>

        <div>
          <p class="mb-2 text-sm font-medium text-text-secondary">请求参数</p>
          <pre
            data-testid="operation-request-params"
            class="max-h-64 overflow-auto rounded-[var(--radius-control)] border border-border-default bg-surface-subtle p-3 text-xs text-text-primary"
          >{{ detailRequestParams }}</pre>
        </div>

        <div v-if="selectedLog?.errorMessage">
          <p class="mb-2 text-sm font-medium text-text-secondary">错误信息</p>
          <p
            data-testid="operation-error-message"
            class="rounded-[var(--radius-control)] border border-[var(--color-danger)] bg-[var(--color-danger-subtle)] px-3 py-2 text-sm text-[var(--color-danger)]"
          >
            {{ selectedLog.errorMessage }}
          </p>
        </div>
      </div>

      <template #footer>
        <Button type="button" variant="outline" @click="closeDetail">
          关闭
        </Button>
      </template>
    </FormDrawer>
  </section>
</template>
