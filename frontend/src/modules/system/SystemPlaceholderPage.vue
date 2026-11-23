<script setup lang="ts">
import { computed } from 'vue';
import { useRoute } from 'vue-router';

const route = useRoute();
const title = computed(() => (
  typeof route.meta.title === 'string' && route.meta.title.length > 0
    ? route.meta.title
    : '系统管理'
));
</script>

<template>
  <div class="mx-auto max-w-3xl">
    <header>
      <h1 data-testid="system-title" class="text-xl font-semibold tracking-tight">{{ title }}</h1>
      <p class="mt-1 text-sm text-text-secondary">完整管理界面将在里程碑 4 提供。</p>
    </header>

    <div class="mt-5 rounded-[var(--radius-card)] border border-dashed border-border-default bg-surface-raised px-5 py-10 text-center">
      <p class="text-sm text-text-secondary">当前模块已完成权限路由接入，管理功能待后续里程碑实现。</p>
    </div>
  </div>
</template>
