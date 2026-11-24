<script setup lang="ts">
import { computed, defineComponent, h, type Component, type PropType } from 'vue';
import { RouterLink } from 'vue-router';
import { usePermissionStore } from '@/stores/permission-store';
import type { MenuNode } from '@/api/types';

const permissions = usePermissionStore();
const navigationMenus = computed(() => permissions.visibleNavigationMenus);

const MenuNodeList: Component = defineComponent({
  name: 'AuthorizationMenuNodeList',
  props: {
    menus: {
      type: Array as PropType<MenuNode[]>,
      required: true,
    },
    depth: {
      type: Number,
      required: true,
    },
  },
  setup(listProperties) {
    return () => h('ul', {
      class: listProperties.depth === 0
        ? 'space-y-1'
        : 'mt-1 ml-3 space-y-1 border-l border-border-default pl-2',
    }, listProperties.menus.map((menuItem) => h('li', { key: menuItem.id }, [
      menuItem.type === 2 && menuItem.routePath
        ? h(RouterLink, {
          to: menuItem.routePath,
          custom: true,
        }, {
          default: ({ href, isActive, isExactActive, navigate }: {
            href: string;
            isActive: boolean;
            isExactActive: boolean;
            navigate: (event: MouseEvent) => void;
          }) => {
            const active = menuItem.routePath === '/' ? isExactActive : isActive;
            return h('a', {
              href,
              'aria-current': active ? 'page' : undefined,
              class: [
                'block rounded-[var(--radius-control)] px-3 py-2 transition-colors',
                active
                  ? 'bg-surface-subtle font-medium text-text-primary'
                  : 'text-text-secondary hover:bg-surface-subtle hover:text-text-primary',
              ],
              onClick: navigate,
            }, menuItem.name);
          },
        })
        : h('p', {
          class: listProperties.depth === 0
            ? 'px-3 pb-1 pt-3 text-xs font-medium text-text-secondary'
            : 'px-3 py-2 text-xs font-medium text-text-secondary',
        }, menuItem.name),
      menuItem.children.length > 0
        ? h(MenuNodeList, { menus: menuItem.children, depth: listProperties.depth + 1 })
        : null,
    ])));
  },
});
</script>

<template>
  <nav aria-label="主导航">
    <MenuNodeList :menus="navigationMenus" :depth="0" />
  </nav>
</template>
