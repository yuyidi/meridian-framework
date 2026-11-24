import { flushPromises, mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createMemoryHistory, createRouter, type Router } from 'vue-router';
import LoginPage from './LoginPage.vue';
import { login } from '@/api/auth';
import { useAuthStore } from '@/stores/auth-store';
import { usePermissionStore } from '@/stores/permission-store';
import { useUserStore } from '@/stores/user-store';
import type { LoginResponse, ProfileResponse } from '@/api/types';

vi.mock('@/api/auth', () => ({ login: vi.fn() }));

const session: LoginResponse = {
  accessToken: 'access-token',
  expiresIn: 900,
  user: { id: '1', username: 'admin', nickname: 'Administrator', roles: ['ADMIN'] },
};

const profile: ProfileResponse = { ...session.user, email: 'admin@example.com', phone: '13800000000' };

function createLoginRouter(): Router {
  return createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/login', component: LoginPage },
      { path: '/', component: { template: '<div>workbench</div>' } },
      { path: '/dashboard', component: { template: '<div>dashboard</div>' } },
    ],
  });
}

async function mountLoginPage(router: Router, initialPath = '/login') {
  await router.push(initialPath);
  await router.isReady();

  const wrapper = mount(LoginPage, { global: { plugins: [router] } });
  await flushPromises();

  return wrapper;
}

describe('login page', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    vi.mocked(login).mockReset().mockResolvedValue(session);
  });

  it('logs in, stores the user, loads authorization data, and redirects safely', async () => {
    const router = createLoginRouter();
    const wrapper = await mountLoginPage(router, '/login?redirect=/dashboard');
    const auth = useAuthStore();
    const user = useUserStore();
    const permissions = usePermissionStore();
    const loadSpy = vi.spyOn(permissions, 'loadCurrentUser').mockResolvedValue(profile);
    const replaceSpy = vi.spyOn(router, 'replace').mockResolvedValue(undefined);

    await wrapper.find('input[type="text"]').setValue('admin');
    await wrapper.find('input[type="password"]').setValue('password');
    await wrapper.find('form').trigger('submit');
    await flushPromises();

    expect(login).toHaveBeenCalledWith('admin', 'password');
    expect(auth.isAuthenticated).toBe(true);
    expect(user.user).toEqual(session.user);
    expect(loadSpy).toHaveBeenCalledTimes(1);
    expect(replaceSpy).toHaveBeenCalledWith('/dashboard');
    expect(wrapper.find('[data-testid="login-error"]').exists()).toBe(false);
  });

  it('uses the workbench when the redirect query is unsafe', async () => {
    const router = createLoginRouter();
    await router.push('/login?redirect=//evil.example');
    await router.isReady();
    const wrapper = mount(LoginPage, { global: { plugins: [router] } });
    await flushPromises();
    const permissions = usePermissionStore();
    vi.spyOn(permissions, 'loadCurrentUser').mockResolvedValue(profile);
    const replaceSpy = vi.spyOn(router, 'replace').mockResolvedValue(undefined);

    await wrapper.find('form').trigger('submit');
    await flushPromises();

    expect(replaceSpy).toHaveBeenCalledWith('/');
  });

  it('keeps submission disabled and restores the button after login completes', async () => {
    const router = createLoginRouter();
    const wrapper = await mountLoginPage(router);
    const permissions = usePermissionStore();
    let resolveLogin: ((value: LoginResponse) => void) | undefined;
    vi.mocked(login).mockReset().mockImplementation(() => new Promise<LoginResponse>((resolve) => {
      resolveLogin = resolve;
    }));
    vi.spyOn(permissions, 'loadCurrentUser').mockResolvedValue(profile);

    await wrapper.find('form').trigger('submit');
    expect(wrapper.find('button[type="submit"]').attributes('disabled')).toBeDefined();

    resolveLogin?.(session);
    await flushPromises();

    expect(wrapper.find('button[type="submit"]').attributes('disabled')).toBeUndefined();
  });

  it('shows a backend error without changing the session or navigation', async () => {
    const router = createLoginRouter();
    const wrapper = await mountLoginPage(router);
    const user = useUserStore();
    const permissions = usePermissionStore();
    vi.mocked(login).mockReset().mockRejectedValue(new Error('用户名或密码错误'));
    const loadSpy = vi.spyOn(permissions, 'loadCurrentUser');
    const replaceSpy = vi.spyOn(router, 'replace').mockResolvedValue(undefined);

    await wrapper.find('form').trigger('submit');
    await flushPromises();

    expect(wrapper.find('[data-testid="login-error"]').text()).toBe('用户名或密码错误');
    expect(user.user).toBeNull();
    expect(loadSpy).not.toHaveBeenCalled();
    expect(replaceSpy).not.toHaveBeenCalled();
  });
});
