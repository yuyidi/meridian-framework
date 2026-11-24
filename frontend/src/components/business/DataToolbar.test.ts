import { mount } from '@vue/test-utils';
import { describe, expect, it } from 'vitest';
import DataToolbar from './DataToolbar.vue';

describe('DataToolbar', () => {
  it('emits search input events and supports action and filter slots', async () => {
    const wrapper = mount(DataToolbar, {
      props: { search: 'admin', loading: false, placeholder: 'Search users' },
      slots: {
        action: '<button type="button">New user</button>',
        filters: '<select data-testid="status-filter"><option value="">All</option></select>',
      },
    });

    const input = wrapper.find('input[type="search"]');
    expect(input.attributes('placeholder')).toBe('Search users');
    expect(input.attributes('aria-label')).toBe('Search users');
    expect((input.element as HTMLInputElement).value).toBe('admin');
    expect(wrapper.find('[data-testid="toolbar-filters"]').exists()).toBe(true);
    expect(wrapper.find('[data-testid="status-filter"]').exists()).toBe(true);

    await input.setValue('jane');
    expect(wrapper.emitted('update:search')?.at(-1)).toEqual(['jane']);

    await wrapper.setProps({ search: 'jane' });
    await wrapper.find('form').trigger('submit.prevent');
    expect(wrapper.emitted('search')?.at(-1)).toEqual(['jane']);
    expect(wrapper.find('[data-testid="toolbar-action"]').text()).toBe('New user');
  });

  it('disables search while loading', () => {
    const wrapper = mount(DataToolbar, {
      props: { search: '', loading: true, placeholder: 'Search users' },
    });

    expect(wrapper.find('input[type="search"]').attributes('disabled')).toBeDefined();
  });
});
