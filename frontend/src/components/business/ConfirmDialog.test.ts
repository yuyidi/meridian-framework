import { mount } from '@vue/test-utils';
import { nextTick } from 'vue';
import { afterEach, describe, expect, it } from 'vitest';
import ConfirmDialog from './ConfirmDialog.vue';
import FormDrawer from './FormDrawer.vue';

const dialogProperties = {
  open: true,
  title: 'Delete user',
  description: 'This action cannot be undone.',
  confirmText: 'Delete',
  danger: true,
};

function dispatchTab(element: Element, shiftKey = false) {
  element.dispatchEvent(new KeyboardEvent('keydown', {
    key: 'Tab',
    shiftKey,
    bubbles: true,
    cancelable: true,
  }));
}

describe('ConfirmDialog', () => {
  afterEach(() => {
    document.body.className = '';
    document.body.querySelectorAll('[role="dialog"]').forEach((element) => element.remove());
    document.body.querySelectorAll('[data-testid="focus-trigger"]').forEach((element) => element.remove());
  });

  it('emits confirm and cancel, tokenizes danger styling, and restores focus after close', async () => {
    const trigger = document.createElement('button');
    trigger.dataset.testid = 'focus-trigger';
    document.body.appendChild(trigger);
    trigger.focus();

    const wrapper = mount(ConfirmDialog, {
      props: dialogProperties,
      attachTo: document.body,
    });
    await nextTick();

    const dialog = document.body.querySelector('[role="dialog"]');
    const confirm = document.body.querySelector<HTMLElement>('[data-testid="dialog-confirm"]');
    const cancel = document.body.querySelector<HTMLElement>('[data-testid="dialog-cancel"]');
    expect(dialog?.getAttribute('aria-labelledby')).toBe(dialog?.querySelector('h2')?.id);
    expect(dialog?.textContent).toContain('This action cannot be undone.');
    expect(confirm?.className).toContain('bg-[var(--color-danger)]');
    expect(confirm?.className).toContain('hover:bg-[var(--color-danger-hover)]');
    expect(document.body.classList.contains('overflow-hidden')).toBe(true);
    expect(document.activeElement).toBe(dialog);

    confirm?.dispatchEvent(new MouseEvent('click', { bubbles: true }));
    await nextTick();
    cancel?.dispatchEvent(new MouseEvent('click', { bubbles: true }));
    await nextTick();

    expect(wrapper.emitted('confirm')).toHaveLength(1);
    expect(wrapper.emitted('cancel')).toHaveLength(1);

    await wrapper.setProps({ open: false });
    await nextTick();
    expect(document.body.classList.contains('overflow-hidden')).toBe(false);
    expect(document.body.querySelector('[role="dialog"]')).toBeNull();
    expect(document.activeElement).toBe(trigger);
    wrapper.unmount();
    trigger.remove();
  });

  it('cycles Tab focus between the first and last modal controls', async () => {
    const wrapper = mount(ConfirmDialog, {
      props: dialogProperties,
      attachTo: document.body,
    });
    await nextTick();

    const confirm = document.body.querySelector<HTMLElement>('[data-testid="dialog-confirm"]');
    const cancel = document.body.querySelector<HTMLElement>('[data-testid="dialog-cancel"]');

    confirm?.focus();
    dispatchTab(confirm!);
    await nextTick();
    expect(document.activeElement).toBe(cancel);

    cancel?.focus();
    dispatchTab(cancel!, true);
    await nextTick();
    expect(document.activeElement).toBe(confirm);
    wrapper.unmount();
  });

  it('keeps the body locked when a dialog closes above an open drawer', async () => {
    const drawer = mount(FormDrawer, {
      props: { open: true, title: 'Edit user', saving: false },
      attachTo: document.body,
    });
    const dialog = mount(ConfirmDialog, {
      props: dialogProperties,
      attachTo: document.body,
    });
    await nextTick();

    expect(document.body.classList.contains('overflow-hidden')).toBe(true);
    await dialog.setProps({ open: false });
    await nextTick();
    expect(document.body.classList.contains('overflow-hidden')).toBe(true);

    drawer.unmount();
    expect(document.body.classList.contains('overflow-hidden')).toBe(false);
  });
});
