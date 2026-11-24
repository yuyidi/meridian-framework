import { mount } from '@vue/test-utils';
import { nextTick } from 'vue';
import { afterEach, describe, expect, it } from 'vitest';
import DetailDrawer from './DetailDrawer.vue';

function dispatchTab(element: Element, shiftKey = false) {
  element.dispatchEvent(new KeyboardEvent('keydown', {
    key: 'Tab',
    shiftKey,
    bubbles: true,
    cancelable: true,
  }));
}

describe('DetailDrawer', () => {
  afterEach(() => {
    document.body.className = '';
    document.body.querySelectorAll('[role="dialog"]').forEach((element) => element.remove());
  });

  it('renders title and description and emits close', async () => {
    const wrapper = mount(DetailDrawer, {
      props: {
        open: true,
        title: 'Operation log detail',
        description: 'Read-only audit record',
      },
      slots: { default: '<p data-testid="detail-content">Request parameters</p>' },
      attachTo: document.body,
    });
    await nextTick();

    const drawer = document.body.querySelector('[role="dialog"]');
    expect(drawer?.querySelector('h2')?.textContent).toBe('Operation log detail');
    expect(drawer?.textContent).toContain('Read-only audit record');
    expect(drawer?.querySelector('[data-testid="detail-content"]')).not.toBeNull();

    document.body.querySelector<HTMLButtonElement>('[data-testid="detail-drawer-close"]')?.click();
    await nextTick();
    expect(wrapper.emitted('close')).toHaveLength(1);
    wrapper.unmount();
  });

  it('traps focus and restores the opener', async () => {
    const trigger = document.createElement('button');
    trigger.dataset.testid = 'detail-focus-trigger';
    document.body.appendChild(trigger);
    trigger.focus();

    const wrapper = mount(DetailDrawer, {
      props: { open: true, title: 'Detail' },
      attachTo: document.body,
    });
    await nextTick();

    const close = document.body.querySelector<HTMLElement>('[data-testid="detail-drawer-close"]');
    expect(document.activeElement).toBe(document.body.querySelector('[role="dialog"]'));

    close?.focus();
    dispatchTab(close!, true);
    await nextTick();
    expect(document.activeElement).toBe(close);

    await wrapper.setProps({ open: false });
    await nextTick();
    expect(document.activeElement).toBe(trigger);
    wrapper.unmount();
    trigger.remove();
  });
});
