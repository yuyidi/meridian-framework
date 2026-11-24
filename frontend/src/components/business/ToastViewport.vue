<script setup lang="ts">
import { useToast } from '@/lib/toast';
import Toast from './Toast.vue';

const toast = useToast();
</script>

<template>
  <Teleport to="body">
    <div
      data-testid="toast-viewport"
      aria-live="polite"
      aria-label="通知"
      class="pointer-events-none fixed bottom-4 right-4 z-[60] flex flex-col items-end gap-2"
    >
      <Toast
        v-for="item in toast.toasts"
        :key="item.id"
        :title="item.title"
        :description="item.description"
        :variant="item.variant"
        @close="toast.dismiss(item.id)"
      />
    </div>
  </Teleport>
</template>
