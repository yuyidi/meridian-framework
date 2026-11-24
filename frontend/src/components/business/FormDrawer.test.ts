import { mount } from '@vue/test-utils';
import { nextTick } from 'vue';
import { afterEach, describe, expect, it } from 'vitest';
import FormDrawer from './FormDrawer.vue';

function dispatchTab(element: Element, shiftKey = false) {
  element.dispatchEvent(new KeyboardEvent('keydown', {
    key: 'Tab',
    shiftKey,
    bubbles: true,
    cancelable: true,
  }));
}

describe('FormDrawer', () => {
  afterEach(() => {
    document.body.className = '';
    document.body.querySelectorAll('[role="dialog"]').forEach((element) => element.remove());
    document.body.querySelectorAll('[data-testid="focus-trigger"]').forEach((element) => element.remove());
  });

  it('emits close and renders default slot, footer slot, and saving state', async () => {
    const wrapper = mount(FormDrawer, {
      props: { open: true, title: 'Edit user', saving: true },
      slots: {
        default: '<input aria-label="Name" />',
        footer: '<button type="submit">Save changes</button>',
      },
      attachTo: document.body,
    });

    const drawer = document.body.querySelector('[role="dialog"]');
    expect(drawer?.querySelector('h2')?.textContent).toBe('Edit user');
    expect(drawer?.getAttribute('aria-labelledby')).toBe(drawer?.querySelector('h2')?.id);
    expect(drawer?.textContent).toContain('Edit user');
    expect(drawer?.querySelector('input[aria-label="Name"]')).not.toBeNull();
    expect(drawer?.textContent).toContain('Save changes');

    const form = document.body.querySelector('form');
    expect(form?.getAttribute('aria-busy')).toBe('true');

    document.body.querySelector<HTMLButtonElement>('[data-testid="drawer-close"]')?.click();
    await nextTick();
    expect(wrapper.emitted('close')).toHaveLength(1);

    await wrapper.setProps({ open: false });
    expect(document.body.querySelector('[role="dialog"]')).toBeNull();
    wrapper.unmount();
  });

  it('cycles Tab focus between the first and last modal controls', async () => {
    const wrapper = mount(FormDrawer, {
      props: { open: true, title: 'Edit user', saving: false },
      slots: { default: '<input aria-label="Name" />' },
      attachTo: document.body,
    });
    await nextTick();

    const close = document.body.querySelector<HTMLElement>('[data-testid="drawer-close"]');
    const submit = Array.from(document.body.querySelectorAll<HTMLElement>('button'))
      .find((button) => button.textContent?.includes('Save'));

    submit?.focus();
    dispatchTab(submit!);
    await nextTick();
    expect(document.activeElement).toBe(close);

    close?.focus();
    dispatchTab(close!, true);
    await nextTick();
    expect(document.activeElement).toBe(submit);
    wrapper.unmount();
  });


  it('emits submit when the managed form is submitted', async () => {
    const wrapper = mount(FormDrawer, {
      props: { open: true, title: 'Edit user', saving: false, formTestId: 'user-form' },
      attachTo: document.body,
    });
    await nextTick();

    const form = document.body.querySelector<HTMLFormElement>('[data-testid="user-form"]');
    expect(form).not.toBeNull();
    form?.dispatchEvent(new Event('submit', { bubbles: true, cancelable: true }));
    await nextTick();

    expect(wrapper.emitted('submit')).toHaveLength(1);
    wrapper.unmount();
  });

  it('restores focus to the opener after close', async () => {
    const trigger = document.createElement('button');
    trigger.dataset.testid = 'focus-trigger';
    document.body.appendChild(trigger);
    trigger.focus();

    const wrapper = mount(FormDrawer, {
      props: { open: true, title: 'Edit user', saving: false },
      attachTo: document.body,
    });
    await nextTick();

    expect(document.activeElement).toBe(document.body.querySelector('[role="dialog"]'));
    await wrapper.setProps({ open: false });
    await nextTick();

    expect(document.activeElement).toBe(trigger);
    wrapper.unmount();
    trigger.remove();
  });
});
