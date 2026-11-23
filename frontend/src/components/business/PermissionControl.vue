<script setup lang="ts">
import { computed } from 'vue';
import { RouterLink } from 'vue-router';
import { usePermissionStore } from '@/stores/permission-store';

defineOptions({ inheritAttrs: false });

const props = withDefaults(defineProps<{
  permission: string;
  disabled?: boolean;
  as?: 'button' | 'link';
  to?: string;
}>(), {
  disabled: false,
  as: 'button',
  to: undefined,
});

const permissionStore = usePermissionStore();
const isAuthorized = computed(() => permissionStore.hasPermission(props.permission));

function handleLinkClick(event: MouseEvent, navigate: (event: MouseEvent) => void) {
  if (props.disabled) {
    event.preventDefault();
    event.stopPropagation();
    return;
  }

  navigate(event);
}
</script>

<template>
  <RouterLink
    v-if="isAuthorized && as === 'link'"
    v-slot="{ href, navigate, isExactActive }"
    :to="to"
    custom
  >
    <a
      v-bind="$attrs"
      :href="href"
      :aria-current="isExactActive ? 'page' : undefined"
      :aria-disabled="disabled ? 'true' : undefined"
      :tabindex="disabled ? -1 : undefined"
      :class="disabled ? 'pointer-events-none' : undefined"
      @click="handleLinkClick($event, navigate)"
    >
      <slot />
    </a>
  </RouterLink>
  <button
    v-else-if="isAuthorized"
    v-bind="$attrs"
    type="button"
    :disabled="disabled"
  >
    <slot />
  </button>
</template>
