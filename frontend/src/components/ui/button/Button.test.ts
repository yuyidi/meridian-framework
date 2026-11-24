import { mount } from '@vue/test-utils';
import { describe, expect, it, vi } from 'vitest';
import Button from './Button.vue';

describe('Button', () => {
  it('renders primary variant', () => {
    const wrapper = mount(Button, { props: { type: 'submit' }, slots: { default: 'Sign in' } });
    expect(wrapper.text()).toBe('Sign in');
    expect(wrapper.classes()).toContain('bg-primary');
    expect(wrapper.attributes('type')).toBe('submit');
  });
});

it('forwards click listeners to the native button', async () => {
  const onClick = vi.fn();
  const wrapper = mount(Button, {
    props: { type: 'button' },
    attrs: { onClick },
    slots: { default: 'Click me' },
  });

  await wrapper.find('button').trigger('click');

  expect(onClick).toHaveBeenCalledTimes(1);
});
