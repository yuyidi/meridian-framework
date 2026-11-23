<template>
  <main class="flex min-h-screen items-center justify-center bg-surface-base px-4">
    <section class="w-full max-w-sm rounded-[var(--radius-card)] border border-border-default bg-surface-raised p-7 text-center">
      <p data-testid="forbidden-title" class="text-4xl font-semibold tracking-tight text-primary">403</p>
      <h1 class="mt-3 text-base font-semibold">没有访问权限</h1>
      <p class="mt-2 text-sm text-text-secondary">当前账号未被授权访问此页面。</p>
      <RouterLink
        to="/"
        class="mt-6 inline-flex justify-center rounded-[var(--radius-control)] bg-primary px-4 py-2 text-sm font-medium text-primary-foreground transition-colors hover:bg-primary-strong"
      >
        返回工作台
      </RouterLink>
    </section>
  </main>
</template>
