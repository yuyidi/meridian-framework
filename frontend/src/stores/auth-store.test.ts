import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { createPinia, setActivePinia } from 'pinia';
import { useAuthStore } from './auth-store';
import type { LoginResponse } from '@/api/types';

const session: LoginResponse = {
  accessToken: 'access-token',
  expiresIn: 900,
  user: { id: '1', username: 'admin', nickname: 'Administrator', roles: ['ADMIN'] },
};

describe('auth store', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    vi.useFakeTimers();
    vi.setSystemTime('2026-01-01T00:00:00Z');
  });

  afterEach(() => {
    vi.useRealTimers();
  });

  it('starts without an authenticated session', () => {
    const store = useAuthStore();

    expect(store.accessToken).toBeNull();
    expect(store.expiresAt).toBeNull();
    expect(store.isAuthenticated).toBe(false);
  });

  it('stores an access token and derived expiry', () => {
    const store = useAuthStore();
    store.setSession(session);

    expect(store.accessToken).toBe('access-token');
    expect(store.expiresAt).toBe(Date.parse('2026-01-01T00:00:00Z') + 900_000);
    expect(store.isAuthenticated).toBe(true);
  });

  it('clears the session', () => {
    const store = useAuthStore();
    store.setSession(session);

    store.clearSession();

    expect(store.accessToken).toBeNull();
    expect(store.expiresAt).toBeNull();
    expect(store.isAuthenticated).toBe(false);
  });
});
