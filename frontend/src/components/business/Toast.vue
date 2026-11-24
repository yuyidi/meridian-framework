<script setup lang="ts">
import type { ToastVariant } from '@/lib/toast';

withDefaults(defineProps<{
  title: string;
  description?: string;
  variant: ToastVariant;
}>(), {
  description: undefined,
});

defineEmits<{
  close: [];
}>();
</script>

<template>
  <section
    data-testid="toast"
    class="pointer-events-auto flex w-80 items-start gap-3 rounded-[var(--radius-card)] border bg-surface-raised px-4 py-3 shadow-[var(--shadow-raised)]"
    :class="variant === 'success'
      ? 'border-[var(--color-success)]'
      : variant === 'error'
        ? 'border-[var(--color-danger)]'
        : 'border-[var(--color-info)]'"
  >
    <div class="min-w-0 flex-1">
      <p data-testid="toast-title" class="text-sm font-semibold text-text-primary">{{ title }}</p>
      <p
        v-if="description"
        data-testid="toast-description"
        class="mt-1 text-sm text-text-secondary"
      >{{ description }}</p>
    </div>
    <button
      type="button"
      data-testid="toast-dismiss"
      aria-label="关闭通知"
      class="inline-flex h-7 w-7 shrink-0 items-center justify-center rounded-[var(--radius-control)] text-text-tertiary transition-colors hover:bg-surface-subtle hover:text-text-primary focus-visible:ring-2 focus-visible:ring-[var(--color-border-focus)] focus-visible:outline-none"
      @click="$emit('close')"
    >
      <svg aria-hidden="true" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" class="h-4 w-4">
        <path d="m5 5 10 10M15 5 5 15" stroke-linecap="round" />
      </svg>
    </button>
  </section>
</template>
