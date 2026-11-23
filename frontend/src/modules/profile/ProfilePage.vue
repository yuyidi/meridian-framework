<script setup lang="ts">
import { computed } from 'vue';
import PermissionControl from '@/components/business/PermissionControl.vue';
import { useUserStore } from '@/stores/user-store';

const user = useUserStore();
const currentUser = computed(() => user.user);
const roles = computed(() => currentUser.value?.roles.join('、') || '—');
</script>

<template>
  <div class="mx-auto max-w-3xl">
    <header>
      <h1 class="text-xl font-semibold tracking-tight">个人中心</h1>
      <p class="mt-1 text-sm text-text-secondary">查看当前登录账号的基础信息。</p>
    </header>

    <PermissionControl
      permission="profile:self:update"
      class="mt-4 inline-flex h-9 items-center justify-center rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-4 text-sm font-medium transition-colors hover:bg-surface-subtle focus-visible:ring-2 focus-visible:ring-[var(--color-border-focus)] focus-visible:outline-none"
      data-testid="profile-edit"
    >
      编辑资料
    </PermissionControl>

    <dl class="mt-5 divide-y divide-border-default rounded-[var(--radius-card)] border border-border-default bg-surface-raised">
      <div class="flex items-center justify-between gap-4 px-5 py-4">
        <dt class="text-sm text-text-secondary">昵称</dt>
        <dd data-testid="profile-nickname" class="text-sm font-medium">{{ currentUser?.nickname || '—' }}</dd>
      </div>
      <div class="flex items-center justify-between gap-4 px-5 py-4">
        <dt class="text-sm text-text-secondary">用户名</dt>
        <dd data-testid="profile-username" class="text-sm font-medium">{{ currentUser?.username || '—' }}</dd>
      </div>
      <div class="flex items-center justify-between gap-4 px-5 py-4">
        <dt class="text-sm text-text-secondary">用户 ID</dt>
        <dd data-testid="profile-id" class="text-sm font-medium">{{ currentUser?.id || '—' }}</dd>
      </div>
      <div class="flex items-center justify-between gap-4 px-5 py-4">
        <dt class="text-sm text-text-secondary">角色</dt>
        <dd data-testid="profile-roles" class="text-right text-sm font-medium">{{ roles }}</dd>
      </div>
    </dl>
  </div>
</template>
