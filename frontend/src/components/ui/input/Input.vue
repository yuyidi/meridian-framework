<script setup lang="ts">
import { cn } from '@/lib/utils';

withDefaults(defineProps<{ modelValue?: string; type?: string; placeholder?: string; required?: boolean }>(), {
  modelValue: '',
  type: 'text',
  placeholder: '',
  required: false,
});

defineEmits<{ 'update:modelValue': [value: string] }>();
</script>

<template>
  <input
    :value="modelValue"
    :type="type"
    :placeholder="placeholder"
    :required="required"
    :class="cn('h-9 w-full rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 outline-none focus:ring-2 focus:ring-[var(--color-border-focus)]')"
    @input="$emit('update:modelValue', ($event.target as HTMLInputElement).value)"
  />
</template>
