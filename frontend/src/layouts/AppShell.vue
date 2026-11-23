<script setup lang="ts">
import { computed, ref } from 'vue';
import { useRouter } from 'vue-router';
import { logout } from '@/api/auth';
import { useAuthStore } from '@/stores/auth-store';
import { usePermissionStore } from '@/stores/permission-store';
import { useUserStore } from '@/stores/user-store';

const router = useRouter();
const auth = useAuthStore();
const user = useUserStore();
const permissions = usePermissionStore();

const loggingOut = ref(false);
const currentUser = computed(() => user.user);
const displayName = computed(() => currentUser.value?.nickname || currentUser.value?.username || '未登录');

async function logoutAndRedirect() {
  if (loggingOut.value) {
    return;
  }

  loggingOut.value = true;

  try {
    await logout();
  } catch {
    // Logout is best effort: always end the local session.
  }

  auth.clearSession();
  user.clearUser();
  permissions.clear();
  await router.replace('/login');
  loggingOut.value = false;
}
</script>

<template>
  <div class="flex min-h-screen bg-surface-base">
    <aside class="hidden w-64 shrink-0 border-r border-border-default bg-surface-raised p-4 md:block">
      <p class="text-sm font-semibold">Meridian</p>
      <nav class="mt-6 space-y-1 text-sm">
        <RouterLink to="/" class="block rounded-[var(--radius-control)] bg-surface-subtle px-3 py-2 font-medium">工作台</RouterLink>
      </nav>
    </aside>
    <div class="flex min-w-0 flex-1 flex-col">
      <header class="flex h-14 items-center justify-between border-b border-border-default bg-surface-raised px-5">
        <span class="text-sm font-medium">企业工作台</span>
        <div class="flex items-center gap-3">
          <span data-testid="current-user" class="text-sm text-text-secondary">{{ displayName }}</span>
          <button
            type="button"
            data-testid="logout-button"
            class="rounded-[var(--radius-control)] border border-border-default px-3 py-1.5 text-xs font-medium text-text-secondary hover:bg-surface-subtle disabled:cursor-not-allowed disabled:opacity-60"
            :disabled="loggingOut"
            @click="logoutAndRedirect"
          >
            退出登录
          </button>
        </div>
      </header>
      <main class="flex-1 p-6"><RouterView /></main>
    </div>
  </div>
</template>
