import { mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import AppShell from './AppShell.vue';
import ToastViewport from '@/components/business/ToastViewport.vue';
import { useUserStore } from '@/stores/user-store';
import { describe, expect, it } from 'vitest';
import { createMemoryHistory, createRouter } from 'vue-router';

describe('AppShell', () => {
  it('renders the workbench shell with stable regions', () => {
    const pinia = createPinia();
    setActivePinia(pinia);
    useUserStore().setUser({
      id: '1',
      username: 'admin',
      nickname: 'Administrator',
      email: null,
      phone: null,
      roles: ['SUPER_ADMIN'],
    });

    const router = createRouter({
      history: createMemoryHistory(),
      routes: [{ path: '/', component: { template: '<div />' } }],
    });

    const wrapper = mount(AppShell, {
      global: {
        plugins: [pinia, router],
        stubs: {
          RouterView: { template: '<div data-testid="router-view">page</div>' },
          AppMenu: { template: '<nav data-testid="app-menu" />' },
        },
      },
    });

    expect(wrapper.find('[data-testid="app-sidebar"]').exists()).toBe(true);
    expect(wrapper.find('[data-testid="app-header"]').exists()).toBe(true);
    expect(wrapper.find('[data-testid="app-main"]').exists()).toBe(true);
    expect(wrapper.find('[data-testid="router-view"]').exists()).toBe(true);
    expect(wrapper.find('[data-testid="current-user"]').text()).toContain('Administrator');
    expect(wrapper.find('[data-testid="logout-button"]').exists()).toBe(true);
    expect(wrapper.findComponent(ToastViewport).exists()).toBe(true);
  });
});
