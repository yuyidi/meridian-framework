<script setup lang="ts">
import { onMounted, ref, watch } from 'vue';
import { loadDictOptions } from '@/api/system/dict';
import type { DictItemOptionResponse } from '@/api/system/types';

const props = withDefaults(defineProps<{
  code: string;
  modelValue: string | null;
  placeholder?: string;
  disabled?: boolean;
}>(), {
  placeholder: '请选择',
  disabled: false,
});

const emit = defineEmits<{
  'update:modelValue': [value: string | null];
}>();

const options = ref<DictItemOptionResponse[]>([]);
const loading = ref(false);
const error = ref<string | null>(null);
let requestGeneration = 0;

function selectValue(event: Event): void {
  const value = (event.target as HTMLSelectElement).value;
  emit('update:modelValue', value === '' ? null : value);
}

async function loadOptions(): Promise<void> {
  const request = ++requestGeneration;
  loading.value = true;
  error.value = null;

  try {
    const loadedOptions = await loadDictOptions(props.code);
    if (request !== requestGeneration) {
      return;
    }
    options.value = loadedOptions;
  } catch (requestError) {
    if (request !== requestGeneration) {
      return;
    }
    error.value = requestError instanceof Error ? requestError.message : '字典选项加载失败';
  } finally {
    if (request === requestGeneration) {
      loading.value = false;
    }
  }
}

watch(
  () => props.code,
  () => {
    void loadOptions();
  },
);

onMounted(() => {
  void loadOptions();
});
</script>

<template>
  <div class="space-y-1.5">
    <select
      :value="modelValue"
      :disabled="disabled || loading"
      :aria-busy="loading ? 'true' : undefined"
      :aria-invalid="error ? 'true' : undefined"
      class="h-9 w-full rounded-[var(--radius-control)] border border-border-default bg-surface-raised px-3 text-sm text-text-primary outline-none focus:ring-2 focus:ring-[var(--color-border-focus)] disabled:cursor-not-allowed disabled:bg-surface-subtle disabled:text-text-tertiary"
      @change="selectValue"
    >
      <option value="">{{ loading ? '正在加载…' : placeholder }}</option>
      <option v-for="option in options" :key="option.id" :value="option.value">
        {{ option.label }}
      </option>
    </select>
    <p v-if="error" role="alert" class="text-sm text-[var(--color-danger)]">
      {{ error }}
    </p>
  </div>
</template>
