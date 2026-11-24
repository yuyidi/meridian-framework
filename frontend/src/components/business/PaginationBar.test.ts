import { mount } from '@vue/test-utils';
import { describe, expect, it } from 'vitest';
import PaginationBar from './PaginationBar.vue';

describe('PaginationBar', () => {
  it('disables previous and next correctly and emits page changes', async () => {
    const wrapper = mount(PaginationBar, {
      props: { page: 2, size: 10, total: 25 },
    });

    const previous = wrapper.find('[data-testid="pagination-previous"]');
    const next = wrapper.find('[data-testid="pagination-next"]');
    expect(previous.attributes('disabled')).toBeUndefined();
    expect(next.attributes('disabled')).toBeUndefined();
    expect(wrapper.find('[data-testid="pagination-summary"]').text())
      .toBe('第 2 / 3 页 · 共 25 条');

    await next.trigger('click');
    expect(wrapper.emitted('update:page')?.at(-1)).toEqual([3]);

    await wrapper.setProps({ page: 1 });
    expect(wrapper.find('[data-testid="pagination-previous"]').attributes('disabled')).toBeDefined();

    await wrapper.setProps({ page: 3 });
    expect(wrapper.find('[data-testid="pagination-next"]').attributes('disabled')).toBeDefined();
  });
});
