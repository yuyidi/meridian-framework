<script setup lang="ts">
defineProps<{
  title: string;
  description?: string;
}>();
</script>

<template>
  <header class="mb-6 flex flex-col gap-4 border-b border-border-default pb-5 sm:flex-row sm:items-start sm:justify-between">
    <div class="min-w-0 space-y-1">
      <h1 class="truncate text-xl font-semibold tracking-tight text-text-primary">{{ title }}</h1>
      <p v-if="description" class="text-sm text-text-secondary">{{ description }}</p>
    </div>
    <div v-if="$slots.action" class="flex shrink-0 items-center gap-3">
      <slot name="action" />
    </div>
  </header>
</template>
