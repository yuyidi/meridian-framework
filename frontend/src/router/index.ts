import { createRouter, createWebHistory } from 'vue-router';
import AppShell from '@/layouts/AppShell.vue';
import AuthLayout from '@/layouts/AuthLayout.vue';

export function createMeridianRouter() {
  return createRouter({
    history: createWebHistory(),
    routes: [
      {
        path: '/login',
        component: AuthLayout,
        children: [{ path: '', name: 'login', component: () => import('@/modules/auth/LoginPage.vue') }],
      },
      {
        path: '/',
        component: AppShell,
        children: [{ path: '', name: 'workbench', component: () => import('@/modules/dashboard/WorkbenchPage.vue') }],
      },
    ],
  });
}
