import { ref } from 'vue';
import { defineStore } from 'pinia';
import type { ProfileResponse, TokenUser } from '@/api/types';

export const useUserStore = defineStore('user', () => {
  const user = ref<TokenUser | ProfileResponse | null>(null);

  function setUser(value: TokenUser | ProfileResponse) {
    user.value = value;
  }

  function setProfile(value: ProfileResponse) {
    user.value = value;
  }

  function clearUser() {
    user.value = null;
  }

  return { user, setUser, setProfile, clearUser };
});
