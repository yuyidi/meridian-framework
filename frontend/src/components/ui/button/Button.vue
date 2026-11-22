<script setup lang="ts">
import { cva } from 'class-variance-authority';
import { computed } from 'vue';
import { cn } from '@/lib/utils';

const variants = cva(
  'inline-flex h-9 items-center justify-center rounded-[var(--radius-control)] px-4 text-sm font-medium transition-colors disabled:opacity-50 focus-visible:ring-2 focus-visible:ring-[var(--color-border-focus)] focus-visible:outline-none',
  {
    variants: {
      variant: {
        primary: 'bg-primary text-white hover:bg-[var(--color-primary-hover)]',
        outline: 'border border-border-default bg-surface-raised hover:bg-surface-subtle',
        ghost: 'hover:bg-surface-subtle',
      },
    },
    defaultVariants: { variant: 'primary' },
  },
);

const props = withDefaults(defineProps<{ type?: 'button' | 'submit' | 'reset'; variant?: 'primary' | 'outline' | 'ghost' }>(), {
  type: 'button',
  variant: 'primary',
});

const classes = computed(() => cn(variants({ variant: props.variant })));
</script>

<template>
  <button :type="type" :class="classes"><slot /></button>
</template>
