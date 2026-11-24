import { ref } from 'vue';
import { defineStore } from 'pinia';

export type ToastVariant = 'success' | 'error' | 'info';

export interface ToastItem {
  id: number;
  title: string;
  description?: string;
  variant: ToastVariant;
}

export const useToast = defineStore('toast', () => {
  const toasts = ref<ToastItem[]>([]);
  let nextId = 1;

  function dismiss(id: number) {
    toasts.value = toasts.value.filter((toast) => toast.id !== id);
  }

  function push(variant: ToastVariant, title: string, description?: string): number {
    const id = nextId++;
    toasts.value = [...toasts.value, { id, title, description, variant }];
    window.setTimeout(() => dismiss(id), 4000);
    return id;
  }

  function success(title: string, description?: string) {
    return push('success', title, description);
  }

  function error(title: string, description?: string) {
    return push('error', title, description);
  }

  function info(title: string, description?: string) {
    return push('info', title, description);
  }

  return { toasts, success, error, info, dismiss };
});
