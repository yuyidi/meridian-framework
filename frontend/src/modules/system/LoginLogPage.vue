<script setup lang="ts">
import { computed, onMounted, ref } from 'vue';
import { loadLoginLogs } from '@/api/system/log';
import type { LoginLogPageRequest, LoginLogResponse, PageResult } from '@/api/system/types';
import DataTable from '@/components/business/DataTable.vue';
import DataToolbar from '@/components/business/DataToolbar.vue';
import PageHeader from '@/components/business/PageHeader.vue';
import PaginationBar from '@/components/business/PaginationBar.vue';
import StatusBadge from '@/components/business/StatusBadge.vue';

const logs = ref<LoginLogResponse[]>([]);
const total = ref(0);
const page = ref(1);
const size = ref(20);
const loading = ref(false);
const error = ref<string | null>(null);

const keyword = ref('');
const result = ref<'' | 'SUCCESS' | 'FAILED'>('');
const startTime = ref('');
const endTime = ref('');

const columns = [
  { key: 'username', label: '用户名' },
  { key: 'ip', label: 'IP' },
  { key: 'loginResult', label: '结果' },
  { key: 'failureReason', label: '失败原因' },
  { key: 'userAgent', label: 'User-Agent' },
  { key: 'loginAt', label: '登录时间' },
];

const rows = computed<Record<string, unknown>[]>(() =>
  logs.value.map((log) => ({ ...log })),
);

function loginStatus(loginResult: LoginLogResponse['loginResult']): number {
  return loginResult === 'SUCCESS' ? 1 : 0;
}

function loginLabel(loginResult: LoginLogResponse['loginResult']): string {
  return loginResult === 'SUCCESS' ? '成功' : '失败';
}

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

function buildRequest(): LoginLogPageRequest {
  return {
    page: page.value,
    size: size.value,
    keyword: keyword.value.trim() || undefined,
    result: result.value || undefined,
    startTime: startTime.value || undefined,
    endTime: endTime.value || undefined,
  };
}

async function refreshLogs() {
  if (!hasValidDateRange()) {
    return;
  }

  loading.value = true;
  error.value = null;

  try {
    const resultPage: PageResult<LoginLogResponse> = await loadLoginLogs(buildRequest());
    logs.value = resultPage.records;
    total.value = resultPage.total;
    page.value = resultPage.page;
    size.value = resultPage.size;
  } catch (requestError) {
    error.value = requestError instanceof Error ? requestError.message : '登录日志加载失败';
    logs.value = [];
    total.value = 0;
  } finally {
    loading.value = false;
  }
}

function submitFilters() {
  page.value = 1;
  void refreshLogs();
}

function changePage(nextPage: number) {
  page.value = nextPage;
  void refreshLogs();
}

onMounted(refreshLogs);
</script>

<template>
  <section class="space-y-6">
    <PageHeader
      title="登录日志"
      description="查看用户登录成功与失败记录"
    />

    <DataToolbar
      v-model:search="keyword"
      :loading="loading"
      placeholder="搜索用户名或 IP"
      @search="submitFilters"
    >
      <template #action>
        <select
          v-model="result"
          data-testid="login-result-filter"
          aria-label="登录结果"
          class="h-9 rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 text-sm text-text-primary outline-none focus:ring-2 focus:ring-[var(--color-border-focus)]"
        >
          <option value="">全部结果</option>
          <option value="SUCCESS">成功</option>
          <option value="FAILED">失败</option>
        </select>

        <input
          v-model="startTime"
          data-testid="login-start-time"
          type="datetime-local"
          step="1"
          aria-label="开始时间"
          class="h-9 rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 text-sm text-text-primary outline-none focus:ring-2 focus:ring-[var(--color-border-focus)]"
        >

        <input
          v-model="endTime"
          data-testid="login-end-time"
          type="datetime-local"
          step="1"
          aria-label="结束时间"
          class="h-9 rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 text-sm text-text-primary outline-none focus:ring-2 focus:ring-[var(--color-border-focus)]"
        >
      </template>
    </DataToolbar>

    <p
      v-if="error"
      data-testid="login-log-error"
      role="alert"
      class="rounded-[var(--radius-control)] border border-[var(--color-danger)] bg-[var(--color-danger-subtle)] px-3 py-2 text-sm text-[var(--color-danger)]"
    >
      {{ error }}
    </p>

    <DataTable
      :columns="columns"
      :rows="rows"
      :loading="loading"
      empty="暂无登录日志"
    >
      <template #cell-loginResult="{ row }">
        <StatusBadge
          :status="loginStatus(row.loginResult as LoginLogResponse['loginResult'])"
          :label="loginLabel(row.loginResult as LoginLogResponse['loginResult'])"
        />
      </template>
    </DataTable>

    <PaginationBar
      :page="page"
      :size="size"
      :total="total"
      @update:page="changePage"
    />
  </section>
</template>
