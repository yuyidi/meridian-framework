<script setup lang="ts">
import { cn } from '@/lib/utils';
const props = defineProps<{ class?: string }>();
</script>
<template>
  <section :class="cn('rounded-[var(--radius-card)] border border-border-default bg-surface-raised shadow-[var(--shadow-card)]', props.class)">
    <slot />
  </section>
</template>
