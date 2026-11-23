import { createRouter, createWebHistory } from 'vue-router';
import { configureHttpInterceptors } from '@/api/http';
import AppShell from '@/layouts/AppShell.vue';
import AuthLayout from '@/layouts/AuthLayout.vue';
import { authGuard } from './guards';

export function createMeridianRouter() {
  const router = createRouter({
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

  router.beforeEach(authGuard);
  configureHttpInterceptors(router);

  return router;
}
