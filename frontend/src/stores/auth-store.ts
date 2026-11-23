import { computed, ref } from 'vue';
import { defineStore } from 'pinia';
import type { LoginResponse, RefreshResponse } from '@/api/types';

export const useAuthStore = defineStore('auth', () => {
  const accessToken = ref<string | null>(null);
  const expiresAt = ref<number | null>(null);

  const isAuthenticated = computed(() => Boolean(accessToken.value));

  function setSession(value: LoginResponse | RefreshResponse) {
    accessToken.value = value.accessToken;
    expiresAt.value = Date.now() + value.expiresIn * 1000;
  }

  function clearSession() {
    accessToken.value = null;
    expiresAt.value = null;
  }

  return { accessToken, expiresAt, isAuthenticated, setSession, clearSession };
});
