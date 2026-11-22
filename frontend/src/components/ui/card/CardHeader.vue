<script setup lang="ts">
import { cn } from '@/lib/utils';
const props = defineProps<{ class?: string }>();
</script>

<template>
  <header :class="cn('flex items-start justify-between gap-4 p-5 pb-0', props.class)">
    <slot />
  </header>
</template>
