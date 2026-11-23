import { flushPromises, mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { beforeEach, describe, expect, it } from 'vitest';
import { createMemoryHistory, createRouter, type Router } from 'vue-router';
import PermissionControl from './PermissionControl.vue';
import { usePermissionStore } from '@/stores/permission-store';

function createTestRouter(): Router {
  return createRouter({
    history: createMemoryHistory(),
    routes: [
      { path: '/profile', name: 'profile', component: { template: '<div />' } },
      { path: '/settings', name: 'settings', component: { template: '<div />' } },
    ],
  });
}

async function mountControl(properties: {
  permission: string;
  disabled?: boolean;
  as?: 'button' | 'link';
  to?: string;
} & Record<string, unknown>) {
  const router = createTestRouter();
  await router.push('/profile');
  await router.isReady();

  return mount(PermissionControl, {
    props: properties,
    slots: { default: '<span data-testid="control-content">Action</span>' },
    global: { plugins: [router] },
  });
}

describe('PermissionControl', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
  });

  it('renders slot content when the permission exists', async () => {
    usePermissionStore().setAuthorizationData([], ['profile:self:update'], ['USER']);

    const wrapper = await mountControl({ permission: 'profile:self:update' });

    expect(wrapper.find('[data-testid="control-content"]').exists()).toBe(true);
    expect(wrapper.find('button').text()).toBe('Action');
  });

  it('does not render slot content when the permission is missing', async () => {
    usePermissionStore().setAuthorizationData([], ['profile:self:view'], ['USER']);

    const wrapper = await mountControl({
      permission: 'profile:self:update',
      disabled: true,
    });

    expect(wrapper.find('[data-testid="control-content"]').exists()).toBe(false);
    expect(wrapper.find('button').exists()).toBe(false);
  });

  it('renders slot content for superadmin', async () => {
    usePermissionStore().setAuthorizationData([], [], ['SUPER_ADMIN']);

    const wrapper = await mountControl({ permission: 'profile:self:update' });

    expect(wrapper.find('[data-testid="control-content"]').exists()).toBe(true);
  });

  it('renders a disabled native button without hiding its content', async () => {
    usePermissionStore().setAuthorizationData([], ['profile:self:update'], ['USER']);

    const wrapper = await mountControl({
      permission: 'profile:self:update',
      disabled: true,
    });

    const button = wrapper.find('button');
    expect(button.exists()).toBe(true);
    expect(button.attributes('disabled')).toBeDefined();
    expect(button.text()).toBe('Action');
  });

  it('does not render content for an unknown permission', async () => {
    usePermissionStore().setAuthorizationData([], ['profile:self:view'], ['USER']);

    const wrapper = await mountControl({ permission: 'unknown:action:update' });

    expect(wrapper.find('[data-testid="control-content"]').exists()).toBe(false);
  });

  it('renders slot content as a router link and navigates', async () => {
    usePermissionStore().setAuthorizationData([], ['profile:self:update'], ['USER']);

    const wrapper = await mountControl({
      permission: 'profile:self:update',
      as: 'link',
      to: '/settings',
      class: 'control-link',
    });

    const link = wrapper.find('a');
    expect(link.exists()).toBe(true);
    expect(link.attributes('href')).toBe('/settings');
    expect(link.classes()).toContain('control-link');
    expect(link.text()).toBe('Action');

    await link.trigger('click');
    await flushPromises();
    expect(wrapper.vm.$router.currentRoute.value.path).toBe('/settings');
  });

  it('marks a disabled router link inaccessible and prevents navigation', async () => {
    usePermissionStore().setAuthorizationData([], ['profile:self:update'], ['USER']);

    const wrapper = await mountControl({
      permission: 'profile:self:update',
      as: 'link',
      to: '/settings',
      disabled: true,
    });

    const link = wrapper.find('a');
    expect(link.attributes('aria-disabled')).toBe('true');
    expect(link.attributes('tabindex')).toBe('-1');
    expect(link.classes()).toContain('pointer-events-none');

    await link.trigger('click');
    await flushPromises();
    expect(wrapper.vm.$router.currentRoute.value.path).toBe('/profile');
  });
});
