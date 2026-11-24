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

describe('StatusBadge custom labels and tones', () => {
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

  it('supports warning, danger, and info tones', () => {
    const warning = mount(StatusBadge, { props: { status: 1, label: '警告', tone: 'warning' } });
    const danger = mount(StatusBadge, { props: { status: 0, label: '错误', tone: 'danger' } });
    const info = mount(StatusBadge, { props: { status: 1, label: '信息', tone: 'info' } });

    expect(warning.attributes('class')).toContain('bg-[var(--color-warning-subtle)]');
    expect(warning.attributes('class')).toContain('text-[var(--color-warning)]');
    expect(danger.attributes('class')).toContain('bg-[var(--color-danger-subtle)]');
    expect(danger.attributes('class')).toContain('text-[var(--color-danger)]');
    expect(info.attributes('class')).toContain('bg-[var(--color-info-subtle)]');
    expect(info.attributes('class')).toContain('text-[var(--color-info)]');
  });
});
