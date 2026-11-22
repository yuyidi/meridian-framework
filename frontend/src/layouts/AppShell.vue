<template>
  <div class="flex min-h-screen bg-surface-base">
    <aside class="hidden w-64 shrink-0 border-r border-border-default bg-surface-raised p-4 md:block">
      <p class="text-sm font-semibold">Meridian</p>
      <nav class="mt-6 space-y-1 text-sm">
        <RouterLink to="/" class="block rounded-[var(--radius-control)] bg-surface-subtle px-3 py-2 font-medium">工作台</RouterLink>
      </nav>
    </aside>
    <div class="flex min-w-0 flex-1 flex-col">
      <header class="flex h-14 items-center justify-between border-b border-border-default bg-surface-raised px-5">
        <span class="text-sm font-medium">企业工作台</span>
        <span class="text-xs text-text-tertiary">Milestone 1</span>
      </header>
      <main class="flex-1 p-6"><RouterView /></main>
    </div>
  </div>
</template>
