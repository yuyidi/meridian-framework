import { mount } from '@vue/test-utils';
import { describe, expect, it } from 'vitest';
import StateMessage from './StateMessage.vue';

describe('StateMessage', () => {
  it('renders loading, empty, and error states with semantics', () => {
    const loading = mount(StateMessage, {
      props: { state: 'loading', message: '正在加载' },
    });
    expect(loading.attributes('role')).toBe('status');
    expect(loading.text()).toContain('正在加载');

    const empty = mount(StateMessage, {
      props: { state: 'empty', message: '暂无数据' },
    });
    expect(empty.attributes('role')).toBe('status');
    expect(empty.text()).toContain('暂无数据');

    const error = mount(StateMessage, {
      props: { state: 'error', message: '加载失败' },
    });
    expect(error.attributes('role')).toBe('alert');
    expect(error.text()).toContain('加载失败');
  });
});
