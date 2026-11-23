import { mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { beforeEach, describe, expect, it } from 'vitest';
import ProfilePage from './ProfilePage.vue';
import { usePermissionStore } from '@/stores/permission-store';
import { useUserStore } from '@/stores/user-store';

const user = {
  id: '1',
  username: 'member',
  nickname: 'Member',
  roles: ['USER'],
};

function mountProfile(permissionCodes: string[], roles: string[]) {
  const pinia = createPinia();
  setActivePinia(pinia);
  useUserStore().setUser(user);
  usePermissionStore().setAuthorizationData([], permissionCodes, roles);

  return mount(ProfilePage, { global: { plugins: [pinia] } });
}

describe('ProfilePage', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
  });

  it('shows the profile edit action for superadmin', () => {
    const wrapper = mountProfile([], ['SUPER_ADMIN']);

    const action = wrapper.find('[data-testid="profile-edit"]');
    expect(action.exists()).toBe(true);
    expect(action.text()).toContain('编辑资料');
    expect(wrapper.findAll('button')).toHaveLength(1);
    expect(wrapper.findAll('button > button')).toHaveLength(0);
    expect(action.classes()).toContain('border-border-default');
    expect(action.classes()).toContain('bg-surface-raised');
  });

  it('hides the profile edit action for a view-only user', () => {
    const wrapper = mountProfile(['profile:self:view'], ['USER']);

    expect(wrapper.find('[data-testid="profile-edit"]').exists()).toBe(false);
  });
});
