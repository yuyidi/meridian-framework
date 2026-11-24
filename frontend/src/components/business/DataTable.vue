<script setup lang="ts">
export interface DataTableColumn {
  key: string;
  label: string;
  align?: 'left' | 'center' | 'right';
  width?: string;
}

withDefaults(defineProps<{
  columns: DataTableColumn[];
  rows: Record<string, unknown>[];
  loading?: boolean;
  error?: string;
  empty?: string;
  density?: 'comfortable' | 'compact';
  caption?: string;
}>(), {
  loading: false,
  error: undefined,
  empty: 'No data',
  density: 'comfortable',
  caption: undefined,
});

const densityClasses: Record<'comfortable' | 'compact', string> = {
  comfortable: 'px-4 py-3',
  compact: 'px-3 py-2',
};

const alignClasses: Record<NonNullable<DataTableColumn['align']>, string> = {
  left: 'text-left',
  center: 'text-center',
  right: 'text-right',
};

function displayValue(value: unknown): string {
  if (value === null || value === undefined) {
    return '';
  }

  return typeof value === 'string' || typeof value === 'number' || typeof value === 'boolean'
    ? String(value)
    : '';
}
</script>

<template>
  <div class="overflow-hidden rounded-[var(--radius-card)] border border-border-default bg-surface-raised shadow-[var(--shadow-card)]">
    <div class="overflow-x-auto">
      <table class="w-full border-collapse text-sm" :aria-busy="loading ? 'true' : undefined">
        <thead class="sticky top-0 z-10">
          <caption v-if="caption" class="sr-only">{{ caption }}</caption>
          <tr class="border-b border-border-default bg-surface-subtle">
            <th
              v-for="column in columns"
              :key="column.key"
              scope="col"
              :style="column.width ? { width: column.width } : undefined"
              :class="['px-4 py-3 font-medium text-text-secondary', alignClasses[column.align ?? 'left']]"
            >{{ column.label }}</th>
          </tr>
        </thead>
        <tbody>
          <template v-if="!loading && !error && rows.length > 0">
            <tr
              v-for="(row, rowIndex) in rows"
              :key="rowIndex"
              class="border-b border-border-default last:border-b-0 hover:bg-surface-subtle/60"
            >
              <td
                v-for="column in columns"
                :key="column.key"
                :class="[densityClasses[density], 'align-middle text-text-primary', alignClasses[column.align ?? 'left']]"
              >
                <slot
                  :name="`cell-${column.key}`"
                  :row="row"
                  :value="row[column.key]"
                >{{ displayValue(row[column.key]) }}</slot>
              </td>
            </tr>
          </template>
          <tr v-if="!loading && !error && rows.length === 0">
            <td :colspan="columns.length || 1" class="px-4 py-12">
              <div role="status" aria-live="polite" class="flex flex-col items-center gap-1 text-center">
                <span class="text-sm font-medium text-text-primary">{{ empty }}</span>
              </div>
            </td>
          </tr>
          <tr v-if="loading">
            <td :colspan="columns.length || 1" class="px-4 py-12">
              <div role="status" aria-live="polite" class="flex flex-col items-center gap-3 text-center">
                <span
                  aria-hidden="true"
                  class="h-6 w-6 animate-spin rounded-full border-2 border-border-default border-t-[var(--color-border-focus)]"
                />
                <span class="text-sm text-text-secondary">Loading…</span>
              </div>
            </td>
          </tr>
          <tr v-if="error">
            <td :colspan="columns.length || 1" class="px-4 py-12">
              <div role="alert" class="flex flex-col items-center gap-2 text-center">
                <span class="text-sm font-medium text-[var(--color-danger)]">{{ error }}</span>
              </div>
            </td>
          </tr>
        </tbody>
      </table>
    </div>
  </div>
</template>
