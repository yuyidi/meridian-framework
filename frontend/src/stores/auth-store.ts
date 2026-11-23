import { computed, ref } from 'vue';
import { defineStore } from 'pinia';
import { login as loginRequest } from '@/api/auth';
import type { LoginResponse, RefreshResponse } from '@/api/types';

export const useAuthStore = defineStore('auth', () => {
  const accessToken = ref<string | null>(null);
  const expiresAt = ref<number | null>(null);

  const isAuthenticated = computed(() => Boolean(accessToken.value));

  function setSession(value: LoginResponse | RefreshResponse) {
    accessToken.value = value.accessToken;
    expiresAt.value = Date.now() + value.expiresIn * 1000;
  }

  async function login(username: string, password: string): Promise<LoginResponse> {
    const session = await loginRequest(username, password);
    setSession(session);
    return session;
  }

  function clearSession() {
    accessToken.value = null;
    expiresAt.value = null;
  }

  return { accessToken, expiresAt, isAuthenticated, setSession, login, clearSession };
});
