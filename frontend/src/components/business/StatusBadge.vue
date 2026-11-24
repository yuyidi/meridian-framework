<script setup lang="ts">
import { computed } from 'vue';

const props = withDefaults(defineProps<{
  status: number;
  label?: string;
  tone?: 'success' | 'warning' | 'danger' | 'info' | 'neutral';
}>(), {
  label: undefined,
  tone: undefined,
});

const isEnabled = computed(() => props.status === 1);
const displayLabel = computed(() => props.label ?? (isEnabled.value ? 'Enabled' : 'Disabled'));
const resolvedTone = computed(() => props.tone ?? (isEnabled.value ? 'success' : 'neutral'));

const toneClasses = computed<Record<string, string>>(() => ({
  success: 'bg-[var(--color-success-subtle)] text-[var(--color-success)]',
  warning: 'bg-[var(--color-warning-subtle)] text-[var(--color-warning)]',
  danger: 'bg-[var(--color-danger-subtle)] text-[var(--color-danger)]',
  info: 'bg-[var(--color-info-subtle)] text-[var(--color-info)]',
  neutral: 'bg-surface-subtle text-text-secondary',
}));
</script>

<template>
  <span
    :data-state="isEnabled ? 'enabled' : 'disabled'"
    :class="[
      'inline-flex h-6 items-center rounded-full px-2.5 text-xs font-medium',
      toneClasses[resolvedTone],
    ]"
  >{{ displayLabel }}</span>
</template>
