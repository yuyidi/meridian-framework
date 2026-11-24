<script setup lang="ts">
import { computed } from 'vue';

const props = withDefaults(defineProps<{
  status: number;
  label?: string;
}>(), {
  label: undefined,
});

const isEnabled = computed(() => props.status === 1);
const displayLabel = computed(() => props.label ?? (isEnabled.value ? 'Enabled' : 'Disabled'));
</script>

<template>
  <span
    :data-state="isEnabled ? 'enabled' : 'disabled'"
    :class="[
      'inline-flex h-6 items-center rounded-full px-2.5 text-xs font-medium',
      isEnabled
        ? 'bg-[var(--color-success-subtle)] text-[var(--color-success)]'
        : 'bg-surface-subtle text-text-secondary',
    ]"
  >{{ displayLabel }}</span>
</template>
