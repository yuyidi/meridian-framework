import { beforeEach, describe, expect, it } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';
import { useUserStore } from './user-store';
import type { TokenUser } from '@/api/types';

const user: TokenUser = {
  id: '1',
  username: 'admin',
  nickname: 'Administrator',
  roles: ['ADMIN'],
};

describe('user store', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
  });

  it('starts without a current user', () => {
    expect(useUserStore().user).toBeNull();
  });

  it('stores and clears the current user', () => {
    const store = useUserStore();

    store.setUser(user);
    expect(store.user).toEqual(user);

    store.clearUser();
    expect(store.user).toBeNull();
  });
});
