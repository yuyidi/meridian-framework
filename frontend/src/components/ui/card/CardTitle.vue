<script setup lang="ts">
import { cn } from '@/lib/utils';
const props = defineProps<{ class?: string }>();
</script>

<template>
  <h2 :class="cn('text-base font-semibold tracking-tight', props.class)">
    <slot />
  </h2>
</template>
