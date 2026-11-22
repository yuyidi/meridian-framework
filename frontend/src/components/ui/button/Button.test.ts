import { mount } from '@vue/test-utils';
import { describe, expect, it } from 'vitest';
import Button from './Button.vue';

describe('Button', () => {
  it('renders primary variant', () => {
    const wrapper = mount(Button, { props: { type: 'submit' }, slots: { default: 'Sign in' } });
    expect(wrapper.text()).toBe('Sign in');
    expect(wrapper.classes()).toContain('bg-primary');
    expect(wrapper.attributes('type')).toBe('submit');
  });
});
