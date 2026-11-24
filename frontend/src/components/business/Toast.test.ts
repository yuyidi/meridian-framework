import { mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import { nextTick } from 'vue';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import Toast from './Toast.vue';
import ToastViewport from './ToastViewport.vue';
import { useToast } from '@/lib/toast';

describe('Toast', () => {
  it('renders success, error, and info variants', () => {
    const success = mount(Toast, {
      props: { title: 'Saved', description: 'Profile updated', variant: 'success' },
    });
    const error = mount(Toast, {
      props: { title: 'Failed', description: 'Unable to save', variant: 'error' },
    });
    const info = mount(Toast, {
      props: { title: 'Notice', variant: 'info' },
    });

    expect(success.find('[data-testid="toast-title"]').text()).toBe('Saved');
    expect(success.find('[data-testid="toast-description"]').text()).toBe('Profile updated');
    expect(success.attributes('class')).toContain('border-[var(--color-success)]');
    expect(error.attributes('class')).toContain('border-[var(--color-danger)]');
    expect(info.attributes('class')).toContain('border-[var(--color-info)]');
  });

  it('emits close from the dismiss button', async () => {
    const wrapper = mount(Toast, {
      props: { title: 'Saved', variant: 'success' },
    });

    await wrapper.find('[data-testid="toast-dismiss"]').trigger('click');

    expect(wrapper.emitted('close')).toHaveLength(1);
  });
});

describe('ToastViewport', () => {
  beforeEach(() => {
    setActivePinia(createPinia());
    vi.useFakeTimers();
  });

  afterEach(() => {
    vi.useRealTimers();
    document.body.querySelectorAll('[data-testid="toast-viewport"]').forEach((element) => element.remove());
  });

  it('renders an accessible live region', () => {
    mount(ToastViewport, {
      global: { plugins: [createPinia()] },
      attachTo: document.body,
    });

    expect(document.body.querySelector('[data-testid="toast-viewport"]')?.getAttribute('aria-live')).toBe('polite');
  });

  it('shows and auto-dismisses toasts', async () => {
    const pinia = createPinia();
    setActivePinia(pinia);
    const toast = useToast();

    mount(ToastViewport, {
      global: { plugins: [pinia] },
      attachTo: document.body,
    });

    toast.success('Saved', 'Profile updated');
    await vi.advanceTimersByTimeAsync(0);
    expect(document.body.querySelector('[data-testid="toast-title"]')?.textContent).toBe('Saved');

    await vi.advanceTimersByTimeAsync(4000);
    expect(document.body.querySelector('[data-testid="toast-title"]')).toBeNull();
  });

  it('supports manual dismissal', async () => {
    const pinia = createPinia();
    setActivePinia(pinia);
    const toast = useToast();

    mount(ToastViewport, {
      global: { plugins: [pinia] },
      attachTo: document.body,
    });

    toast.error('Failed', 'Unable to save');
    await vi.advanceTimersByTimeAsync(0);
    document.body.querySelector<HTMLButtonElement>('[data-testid="toast-dismiss"]')?.click();
    await nextTick();

    expect(document.body.querySelector('[data-testid="toast-title"]')).toBeNull();
  });
});
