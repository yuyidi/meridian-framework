<script setup lang="ts">
import { nextTick, onBeforeUnmount, ref, useId, watch } from 'vue';
import { trapModalFocus, useModalFocus, useModalScrollLock } from '@/lib/modal-behavior';

const props = withDefaults(defineProps<{
  open: boolean;
  title: string;
  description?: string;
  confirmText?: string;
  danger?: boolean;
}>(), {
  description: undefined,
  confirmText: 'Confirm',
  danger: false,
});

const emit = defineEmits<{
  cancel: [];
  confirm: [];
}>();

const titleId = useId();
const descriptionId = useId();
const scrollLock = useModalScrollLock();
const modalFocus = useModalFocus();
const dialogElement = ref<HTMLElement | null>(null);

watch(
  () => props.open,
  async (open, previousOpen) => {
    if (open) {
      if (!previousOpen) {
        modalFocus.capture();
      }

      scrollLock.acquire();
      await nextTick();
      modalFocus.focusContainer(dialogElement.value);
      return;
    }

    if (previousOpen) {
      scrollLock.release();
      modalFocus.restore();
    }
  },
  { immediate: true },
);

onBeforeUnmount(() => {
  scrollLock.release();
  modalFocus.restore();
});

function cancel() {
  emit('cancel');
}
</script>

<template>
  <Teleport to="body">
    <div
      v-if="open"
      class="fixed inset-0 z-50 flex items-center justify-center bg-black/50 p-4"
      @click.self="cancel"
      @keydown.escape="cancel"
      @keydown="trapModalFocus($event, dialogElement)"
    >
      <div
        ref="dialogElement"
        role="dialog"
        aria-modal="true"
        :aria-labelledby="titleId"
        :aria-describedby="description ? descriptionId : undefined"
        tabindex="-1"
        class="w-full max-w-md rounded-[var(--radius-card)] bg-surface-raised p-6 shadow-[var(--shadow-raised)] outline-none"
      >
        <h2 :id="titleId" class="text-lg font-semibold text-text-primary">{{ title }}</h2>
        <p
          v-if="description"
          :id="descriptionId"
          class="mt-2 text-sm text-text-secondary"
        >{{ description }}</p>
        <div class="mt-6 flex justify-end gap-3">
          <button
            type="button"
            data-testid="dialog-cancel"
            class="inline-flex h-9 items-center justify-center rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-4 text-sm font-medium text-text-primary transition-colors hover:bg-surface-subtle focus-visible:ring-2 focus-visible:ring-[var(--color-border-focus)] focus-visible:outline-none"
            @click="cancel"
          >Cancel</button>
          <button
            type="button"
            data-testid="dialog-confirm"
            :class="[
              'inline-flex h-9 items-center justify-center rounded-[var(--radius-control)] px-4 text-sm font-medium text-white transition-colors focus-visible:ring-2 focus-visible:ring-[var(--color-border-focus)] focus-visible:outline-none',
              danger
                ? 'bg-[var(--color-danger)] hover:bg-[var(--color-danger-hover)]'
                : 'bg-primary hover:bg-[var(--color-primary-hover)]',
            ]"
            @click="emit('confirm')"
          >{{ confirmText }}</button>
        </div>
      </div>
    </div>
  </Teleport>
</template>
