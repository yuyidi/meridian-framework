<script setup lang="ts">
import { computed } from 'vue';

const props = defineProps<{
  status: number;
}>();

const isEnabled = computed(() => props.status === 1);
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
  >{{ isEnabled ? 'Enabled' : 'Disabled' }}</span>
</template>
