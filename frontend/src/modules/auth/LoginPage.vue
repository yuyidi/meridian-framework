<script setup lang="ts">
import { computed, reactive, ref } from 'vue';
import { useRoute, useRouter } from 'vue-router';
import { Button } from '@/components/ui/button';
import { Card, CardContent, CardHeader, CardTitle } from '@/components/ui/card';
import { Input } from '@/components/ui/input';
import { useAuthStore } from '@/stores/auth-store';
import { usePermissionStore } from '@/stores/permission-store';
import { useUserStore } from '@/stores/user-store';

const route = useRoute();
const router = useRouter();
const auth = useAuthStore();
const user = useUserStore();
const permissions = usePermissionStore();

const form = reactive({ username: '', password: '' });
const loading = ref(false);
const errorMessage = ref<string | null>(null);

const isSubmitting = computed(() => loading.value);

function safeRedirectTarget(): string {
  const redirect = Array.isArray(route.query.redirect) ? route.query.redirect[0] : route.query.redirect;

  if (!redirect || typeof redirect !== 'string') {
    return '/';
  }

  return redirect.startsWith('/') && !redirect.startsWith('//') && !redirect.includes('\\') ? redirect : '/';
}

async function submitLogin() {
  if (loading.value) {
    return;
  }

  loading.value = true;
  errorMessage.value = null;

  try {
    const session = await auth.login(form.username, form.password);
    user.setUser(session.user);
    await permissions.loadCurrentUser();
    await router.replace(safeRedirectTarget());
  } catch (error) {
    auth.clearSession();
    user.clearUser();
    permissions.clear();
    errorMessage.value = error instanceof Error && error.message ? error.message : '登录失败，请稍后再试';
  } finally {
    loading.value = false;
  }
}
</script>

<template>
  <Card>
    <CardHeader><CardTitle>登录</CardTitle></CardHeader>
    <CardContent>
      <form class="space-y-4" @submit.prevent="submitLogin">
        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">用户名</span>
          <Input v-model="form.username" required placeholder="请输入用户名" />
        </label>
        <label class="block space-y-1.5">
          <span class="text-sm text-text-secondary">密码</span>
          <Input v-model="form.password" required type="password" placeholder="请输入密码" />
        </label>
        <p v-if="errorMessage" data-testid="login-error" class="text-sm text-[var(--color-danger)]">{{ errorMessage }}</p>
        <Button type="submit" class="w-full" :disabled="isSubmitting">登录</Button>
      </form>
    </CardContent>
  </Card>
</template>
