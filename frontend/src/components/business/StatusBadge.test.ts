import { mount } from '@vue/test-utils';
import { describe, expect, it } from 'vitest';
import StatusBadge from './StatusBadge.vue';

describe('StatusBadge', () => {
  it('renders enabled and disabled labels with design tokens', () => {
    const enabled = mount(StatusBadge, { props: { status: 1 } });
    const disabled = mount(StatusBadge, { props: { status: 0 } });

    expect(enabled.text()).toBe('Enabled');
    expect(enabled.attributes('data-state')).toBe('enabled');
    expect(enabled.attributes('class')).toContain('bg-[var(--color-success-subtle)]');
    expect(enabled.attributes('class')).toContain('text-[var(--color-success)]');
    expect(disabled.text()).toBe('Disabled');
    expect(disabled.attributes('data-state')).toBe('disabled');
    expect(disabled.attributes('class')).toContain('bg-surface-subtle');
    expect(disabled.attributes('class')).toContain('text-text-secondary');
  });
});

describe('StatusBadge custom labels', () => {
  it('renders a custom success label while preserving the enabled state', () => {
    const badge = mount(StatusBadge, { props: { status: 1, label: '成功' } });
    expect(badge.text()).toBe('成功');
    expect(badge.attributes('data-state')).toBe('enabled');
  });

  it('renders a custom neutral label while preserving the disabled state', () => {
    const badge = mount(StatusBadge, { props: { status: 0, label: '失败' } });
    expect(badge.text()).toBe('失败');
    expect(badge.attributes('data-state')).toBe('disabled');
  });
});
