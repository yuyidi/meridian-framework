<script setup lang="ts">
import { computed } from 'vue';

const props = withDefaults(defineProps<{
  page?: number;
  size?: number;
  total?: number;
}>(), {
  page: 1,
  size: 10,
  total: 0,
});

const emit = defineEmits<{
  'update:page': [page: number];
}>();

const totalPages = computed(() => Math.max(1, Math.ceil(Math.max(props.total, 0) / Math.max(props.size, 1))));
const previousDisabled = computed(() => props.page <= 1);
const nextDisabled = computed(() => props.page >= totalPages.value);
</script>

<template>
  <nav aria-label="Pagination" class="mt-4 flex flex-col items-center justify-between gap-3 sm:flex-row">
    <p data-testid="pagination-summary" class="text-sm text-text-secondary">第 {{ page }} / {{ totalPages }} 页 · 共 {{ total }} 条</p>
    <div class="flex items-center gap-2">
      <button
        type="button"
        data-testid="pagination-previous"
        :disabled="previousDisabled"
        class="inline-flex h-9 items-center rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 text-sm font-medium text-text-primary transition-colors hover:bg-surface-subtle focus-visible:ring-2 focus-visible:ring-[var(--color-border-focus)] focus-visible:outline-none disabled:cursor-not-allowed disabled:opacity-50"
        @click="!previousDisabled && emit('update:page', page - 1)"
      >
        Previous
      </button>
      <button
        type="button"
        data-testid="pagination-next"
        :disabled="nextDisabled"
        class="inline-flex h-9 items-center rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 text-sm font-medium text-text-primary transition-colors hover:bg-surface-subtle focus-visible:ring-2 focus-visible:ring-[var(--color-border-focus)] focus-visible:outline-none disabled:cursor-not-allowed disabled:opacity-50"
        @click="!nextDisabled && emit('update:page', page + 1)"
      >
        Next
      </button>
    </div>
  </nav>
</template>
