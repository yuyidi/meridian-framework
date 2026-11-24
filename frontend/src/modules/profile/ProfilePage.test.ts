import { flushPromises, mount, type VueWrapper } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { beforeEach, describe, expect, it, vi } from 'vitest';
import { createMemoryHistory, createRouter, type Router } from 'vue-router';
import ProfilePage from './ProfilePage.vue';
import { changePassword, loadProfile, updateProfile } from '@/api/me';
import { useToast } from '@/lib/toast';
import { useAuthStore } from '@/stores/auth-store';
import { usePermissionStore } from '@/stores/permission-store';
import { useUserStore } from '@/stores/user-store';
import type { ProfileResponse } from '@/api/types';

vi.mock('@/lib/toast', () => ({ useToast: vi.fn() }));

const toast = { success: vi.fn(), error: vi.fn(), info: vi.fn(), dismiss: vi.fn(), toasts: [] };

vi.mock('@/api/me', () => ({
  loadProfile: vi.fn(),
  updateProfile: vi.fn(),
  changePassword: vi.fn(),
}));

const profile: ProfileResponse = {
  id: '1',
  username: 'member',
  nickname: 'Member',
  email: 'member@example.com',
  phone: '13800000000',
  roles: ['USER'],
};

const updatedProfile: ProfileResponse = {
  ...profile,
  nickname: 'Updated Member',
  email: 'updated-member@example.com',
  phone: '13900000000',
};

async function createProfileRouter(): Promise<Router> {
  const router = createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/', component: { template: '<div>home</div>' } },
      { path: '/profile', component: ProfilePage },
      { path: '/login', component: { template: '<div>login</div>' } },
    ],
  });
  await router.push('/profile');
  await router.isReady();
  return router;
}

async function mountProfilePage(
  permissionCodes: string[] = ['profile:self:update', 'profile:self:change-password'],
  roles: string[] = ['USER'],
): Promise<{ wrapper: VueWrapper; router: Router }> {
  const pinia = createPinia();
  setActivePinia(pinia);
  usePermissionStore().setAuthorizationData([], permissionCodes, roles);
  const router = await createProfileRouter();

  const wrapper = mount(ProfilePage, {
    global: { plugins: [pinia, router] },
  });
  await flushPromises();
  return { wrapper, router };
}

describe('ProfilePage', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    vi.mocked(useToast).mockReset().mockReturnValue(toast as unknown as ReturnType<typeof useToast>);
    toast.success.mockReset();
    toast.error.mockReset();
    toast.info.mockReset();
    vi.mocked(loadProfile).mockReset();
    vi.mocked(updateProfile).mockReset();
    vi.mocked(changePassword).mockReset();
    vi.mocked(loadProfile).mockResolvedValue(profile);
  });

  it('renders email and phone', async () => {
    const { wrapper } = await mountProfilePage();

    expect(wrapper.text()).toContain('member@example.com');
    expect(wrapper.text()).toContain('13800000000');
    expect(wrapper.find('[data-testid="profile-email"]').exists()).toBe(true);
    expect(wrapper.find('[data-testid="profile-phone"]').exists()).toBe(true);
  });

  it('updates the profile and refreshes the user store', async () => {
    const { wrapper } = await mountProfilePage();
    vi.mocked(updateProfile).mockResolvedValue(updatedProfile);

    await wrapper.find('[data-testid="profile-edit"]').trigger('click');
    await wrapper.find('[data-testid="profile-nickname-input"]').setValue('Updated Member');
    await wrapper.find('[data-testid="profile-email-input"]').setValue('updated-member@example.com');
    await wrapper.find('[data-testid="profile-phone-input"]').setValue('13900000000');
    await wrapper.find('[data-testid="profile-form"]').trigger('submit');
    await flushPromises();

    expect(updateProfile).toHaveBeenCalledWith({
      nickname: 'Updated Member',
      email: 'updated-member@example.com',
      phone: '13900000000',
    });
    const userStore = useUserStore();
    expect(userStore.user).toEqual(updatedProfile);
    expect(wrapper.text()).toContain('Updated Member');
    expect(toast.success).toHaveBeenCalledWith('资料已更新');
  });

  it('hides profile editing for view-only users', async () => {
    const { wrapper } = await mountProfilePage(['profile:self:view'], ['USER']);

    expect(wrapper.find('[data-testid="profile-edit"]').exists()).toBe(false);
    expect(wrapper.find('[data-testid="profile-form"]').exists()).toBe(false);
    expect(wrapper.text()).toContain('member@example.com');
  });

  it('validates the minimum password length before calling the API', async () => {
    const { wrapper } = await mountProfilePage();

    await wrapper.find('[data-testid="current-password-input"]').setValue('current-password');
    await wrapper.find('[data-testid="new-password-input"]').setValue('short');
    await wrapper.find('[data-testid="password-form"]').trigger('submit');
    await flushPromises();

    expect(changePassword).not.toHaveBeenCalled();
    expect(wrapper.find('[data-testid="password-error"]').text())
      .toContain('新密码至少需要 8 个字符');
  });

  it('clears the session and navigates to login after password change', async () => {
    const { wrapper, router } = await mountProfilePage();
    const authStore = useAuthStore();
    const userStore = useUserStore();
    authStore.setSession({
      accessToken: 'access-token',
      expiresIn: 900,
      user: { id: '1', username: 'member', nickname: 'Member', roles: ['USER'] },
    });
    userStore.setUser(profile);
    const replaceSpy = vi.spyOn(router, 'replace').mockResolvedValue(undefined);
    vi.mocked(changePassword).mockResolvedValue();

    await wrapper.find('[data-testid="current-password-input"]').setValue('current-password');
    await wrapper.find('[data-testid="new-password-input"]').setValue('new-strong-password');
    await wrapper.find('[data-testid="password-form"]').trigger('submit');
    await flushPromises();

    expect(changePassword).toHaveBeenCalledWith({
      currentPassword: 'current-password',
      newPassword: 'new-strong-password',
    });
    expect(authStore.accessToken).toBeNull();
    expect(userStore.user).toBeNull();
    expect(replaceSpy).toHaveBeenCalledWith('/login');
  });

  it('renders profile API errors inline', async () => {
    vi.mocked(updateProfile).mockRejectedValue(new Error('profile update failed'));
    const { wrapper } = await mountProfilePage();

    await wrapper.find('[data-testid="profile-edit"]').trigger('click');
    await wrapper.find('[data-testid="profile-nickname-input"]').setValue('Bad Update');
    await wrapper.find('[data-testid="profile-form"]').trigger('submit');
    await flushPromises();

    expect(wrapper.find('[data-testid="profile-error"]').text()).toContain('profile update failed');
  });
});
