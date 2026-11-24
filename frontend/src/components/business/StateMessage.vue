<script setup lang="ts">
withDefaults(defineProps<{
  state: 'loading' | 'empty' | 'error';
  message: string;
}>(), {});
</script>

<template>
  <div
    :role="state === 'error' ? 'alert' : 'status'"
    :aria-live="state === 'error' ? undefined : 'polite'"
    class="flex flex-col items-center gap-2 rounded-[var(--radius-card)] border px-4 py-8 text-center"
    :class="state === 'error'
      ? 'border-[var(--color-danger)] bg-[var(--color-danger-subtle)] text-[var(--color-danger)]'
      : 'border-border-default bg-surface-raised text-text-secondary'"
  >
    <span
      v-if="state === 'loading'"
      aria-hidden="true"
      class="h-5 w-5 animate-spin rounded-full border-2 border-border-default border-t-[var(--color-border-focus)]"
    />
    <span class="text-sm font-medium">{{ message }}</span>
  </div>
</template>
