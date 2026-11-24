<script setup lang="ts">
withDefaults(defineProps<{
  search: string;
  loading?: boolean;
  placeholder?: string;
}>(), {
  loading: false,
  placeholder: 'Search',
});

defineEmits<{
  'update:search': [value: string];
  search: [value: string];
}>();
</script>

<template>
  <form
    class="mb-4 flex flex-col gap-3 sm:flex-row sm:items-center sm:justify-between"
    role="search"
    @submit.prevent="$emit('search', search)"
  >
    <div class="relative w-full sm:max-w-sm">
      <svg
        aria-hidden="true"
        viewBox="0 0 20 20"
        fill="none"
        stroke="currentColor"
        stroke-width="1.5"
        class="pointer-events-none absolute left-3 top-1/2 h-4 w-4 -translate-y-1/2 text-text-tertiary"
      >
        <circle cx="9" cy="9" r="5.25" />
        <path d="m13 13 3.5 3.5" stroke-linecap="round" />
      </svg>
      <input
        :value="search"
        type="search"
        :placeholder="placeholder"
        :aria-label="placeholder || 'Search'"
        :disabled="loading"
        :class="[
          'h-9 w-full rounded-[var(--radius-control)] border border-border-default bg-surface-raised pl-9 pr-3 text-sm text-text-primary outline-none transition placeholder:text-text-tertiary focus:ring-2 focus:ring-[var(--color-border-focus)] disabled:cursor-not-allowed disabled:bg-surface-subtle disabled:text-text-tertiary',
        ]"
        @input="$emit('update:search', ($event.target as HTMLInputElement).value)"
      >
    </div>
    <div class="flex flex-col gap-3 sm:items-end">
      <div
        v-if="$slots.filters"
        data-testid="toolbar-filters"
        class="flex flex-wrap items-center gap-2"
      >
        <slot name="filters" />
      </div>
      <div class="flex items-center justify-end gap-3">
        <span
          v-if="loading"
          role="status"
          aria-live="polite"
          class="text-sm text-text-secondary"
        >Searching…</span>
        <div data-testid="toolbar-action" class="flex items-center gap-3">
          <slot name="action" />
        </div>
      </div>
    </div>
  </form>
</template>
