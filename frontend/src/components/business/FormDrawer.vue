<script setup lang="ts">
import { nextTick, onBeforeUnmount, ref, useId, watch } from 'vue';
import { trapModalFocus, useModalFocus, useModalScrollLock } from '@/lib/modal-behavior';

const props = withDefaults(defineProps<{
  open: boolean;
  title: string;
  saving?: boolean;
  formTestId?: string;
}>(), {
  saving: false,
  formTestId: undefined,
});

const emit = defineEmits<{
  close: [];
  submit: [];
}>();

const titleId = useId();
const scrollLock = useModalScrollLock();
const modalFocus = useModalFocus();
const drawerElement = ref<HTMLElement | null>(null);

watch(
  () => props.open,
  async (open, previousOpen) => {
    if (open) {
      if (!previousOpen) {
        modalFocus.capture();
      }

      scrollLock.acquire();
      await nextTick();
      modalFocus.focusContainer(drawerElement.value);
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

function close() {
  emit('close');
}
</script>

<template>
  <Teleport to="body">
    <div
      v-if="open"
      class="fixed inset-0 z-50 flex justify-end bg-black/50"
      @click.self="close"
      @keydown.escape="close"
      @keydown="trapModalFocus($event, drawerElement)"
    >
      <div
        ref="drawerElement"
        role="dialog"
        aria-modal="true"
        :aria-labelledby="titleId"
        tabindex="-1"
        class="flex h-full w-full max-w-xl flex-col bg-surface-raised shadow-[var(--shadow-raised)] outline-none"
      >
        <header class="flex items-start justify-between border-b border-border-default px-6 py-5">
          <div>
            <h2 :id="titleId" class="text-lg font-semibold text-text-primary">{{ title }}</h2>
            <p v-if="saving" class="mt-1 text-sm text-text-secondary">Saving…</p>
          </div>
          <button
            type="button"
            data-testid="drawer-close"
            aria-label="Close"
            class="inline-flex h-9 w-9 items-center justify-center rounded-[var(--radius-control)] text-text-secondary transition-colors hover:bg-surface-subtle focus-visible:ring-2 focus-visible:ring-[var(--color-border-focus)] focus-visible:outline-none"
            @click="close"
          >
            <svg aria-hidden="true" viewBox="0 0 20 20" fill="none" stroke="currentColor" stroke-width="1.5" class="h-4 w-4">
              <path d="m5 5 10 10M15 5 5 15" stroke-linecap="round" />
            </svg>
          </button>
        </header>
        <form
          :data-testid="formTestId"
          class="flex min-h-0 flex-1 flex-col"
          :aria-busy="saving ? 'true' : undefined"
          @submit.prevent="emit('submit')"
        >
          <div class="min-h-0 flex-1 overflow-y-auto px-6 py-5">
            <slot />
          </div>
          <footer class="flex items-center justify-end gap-3 border-t border-border-default px-6 py-4">
            <slot name="footer">
              <button
                type="button"
                class="inline-flex h-9 items-center justify-center rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-4 text-sm font-medium text-text-primary transition-colors hover:bg-surface-subtle focus-visible:ring-2 focus-visible:ring-[var(--color-border-focus)] focus-visible:outline-none"
                @click="close"
              >Cancel</button>
              <button
                type="submit"
                :disabled="saving"
                class="inline-flex h-9 items-center justify-center rounded-[var(--radius-control)] bg-primary px-4 text-sm font-medium text-white transition-colors hover:bg-[var(--color-primary-hover)] focus-visible:ring-2 focus-visible:ring-[var(--color-border-focus)] focus-visible:outline-none disabled:cursor-not-allowed disabled:opacity-50"
              >{{ saving ? 'Saving…' : 'Save' }}</button>
            </slot>
          </footer>
        </form>
      </div>
    </div>
  </Teleport>
</template>
