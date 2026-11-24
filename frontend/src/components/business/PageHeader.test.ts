import { mount } from '@vue/test-utils';
import { describe, expect, it } from 'vitest';
import PageHeader from './PageHeader.vue';

describe('PageHeader', () => {
  it('renders title, optional description, and the action slot', () => {
    const wrapper = mount(PageHeader, {
      props: {
        title: 'System Users',
        description: 'Manage accounts, roles, and access.',
      },
      slots: { action: '<button type="button">New user</button>' },
    });

    expect(wrapper.find('[data-testid="page-header"]').exists()).toBe(true);
    expect(wrapper.find('[data-testid="page-header-title"]').text()).toBe('System Users');
    expect(wrapper.find('[data-testid="page-header-description"]').text())
      .toBe('Manage accounts, roles, and access.');
    expect(wrapper.find('[data-testid="page-header-action"]').text()).toBe('New user');
  });
});
