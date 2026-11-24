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

    expect(wrapper.find('h1').text()).toBe('System Users');
    expect(wrapper.find('p').text()).toBe('Manage accounts, roles, and access.');
    expect(wrapper.find('button').text()).toBe('New user');
  });
});
