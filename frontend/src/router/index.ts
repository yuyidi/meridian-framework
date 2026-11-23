import { createRouter, createWebHistory } from 'vue-router';
import { configureHttpInterceptors } from '@/api/http';
import AppShell from '@/layouts/AppShell.vue';
import AuthLayout from '@/layouts/AuthLayout.vue';
import ForbiddenPage from '@/pages/ForbiddenPage.vue';
import NotFoundPage from '@/pages/NotFoundPage.vue';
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
        name: 'app',
        component: AppShell,
        children: [],
      },
      { path: '/403', name: 'forbidden', component: ForbiddenPage },
      { path: '/:pathMatch(.*)*', name: 'not-found', component: NotFoundPage },
    ],
  });

  router.beforeEach(async (to) => authGuard(to, router));
  configureHttpInterceptors(router);

  return router;
}
