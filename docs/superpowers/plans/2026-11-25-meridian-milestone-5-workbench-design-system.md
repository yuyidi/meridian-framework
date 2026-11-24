# Meridian Milestone 5: Workbench Design System Implementation Plan

> **For agentic workers:** REQUIRED SUB-SKILL: Use superpowers:subagent-driven-development (recommended) or superpowers:executing-plans to implement this plan task-by-task. Steps use checkbox (`- [ ]`) syntax for tracking.

**Goal:** Upgrade the existing Vue 3 management UI into a cohesive professional workbench design system without discarding the current functional UI.

**Architecture:** This milestone strengthens the existing token and component layer in place. It keeps the current page architecture and progressively improves shell, data display, interaction, state feedback, and accessibility. No new UI framework is introduced.

**Tech Stack:** Vue 3, TypeScript, Tailwind CSS, existing custom components, Vitest, vue-test-utils.

**Spec:** `docs/superpowers/specs/2026-11-22-meridian-framework-design.md`

## Global Constraints

- Do not replace the existing UI wholesale.
- Keep the current route, permission, and API architecture.
- Use only the existing frontend stack; do not add a new UI library.
- TypeScript remains strict.
- Every component change must keep or add unit tests.
- Visual polish must not reduce accessibility.
- All successful responses continue to use numeric `0`.
- IDs crossing API boundaries remain strings.
- Full frontend verification is:
  ```bash
  cd frontend && pnpm test && pnpm typecheck && pnpm build
  ```

---

## Task 0: Expand Design Tokens

**Files:**
- Modify: `frontend/src/styles/tokens.css`
- Modify: `frontend/src/styles/tailwind.css`
- Create: `frontend/src/styles/tokens.test.ts`

**Interfaces:**
- Produces CSS custom properties for:
  - spacing
  - typography
  - elevation
  - focus
  - semantic state colors
- Produces Tailwind theme mappings for those tokens.

- [ ] **Step 1: Write the failing token test**

```ts
import { readFileSync } from 'node:fs';

const css = readFileSync(new URL('./tokens.css', import.meta.url), 'utf8');

describe('design tokens', () => {
  it('defines the complete workbench token set', () => {
    [
      '--space-1',
      '--space-2',
      '--space-3',
      '--space-4',
      '--space-6',
      '--font-size-caption',
      '--font-size-body',
      '--font-size-title',
      '--shadow-card',
      '--shadow-raised',
      '--focus-ring',
      '--color-warning',
      '--color-warning-subtle',
      '--color-info',
      '--color-info-subtle',
    ].forEach((token) => {
      expect(css).toContain(token);
    });
  });
});
```

- [ ] **Step 2: Run the failing test**

```bash
cd frontend && pnpm test -- tokens
```

Expected: fail because the tokens are missing.

- [ ] **Step 3: Implement the token layer**

Add the missing custom properties to `tokens.css` and map the semantic colors into `tailwind.css`.

- [ ] **Step 4: Run the test**

```bash
cd frontend && pnpm test -- tokens
```

Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add frontend/src/styles
git commit -m "feat: expand Meridian design tokens"
```

---

## Task 1: Refine App Shell and Navigation

**Files:**
- Modify: `frontend/src/layouts/AppShell.vue`
- Modify: `frontend/src/components/business/AppMenu.vue`
- Create: `frontend/src/layouts/AppShell.test.ts`

**Interfaces:**
- `AppShell` continues to render the sidebar, header, main area, current user, and logout action.
- `AppMenu` continues to render authorized navigation.
- The shell must expose stable test IDs:
  - `app-sidebar`
  - `app-header`
  - `app-main`
  - `current-user`
  - `logout-button`

- [ ] **Step 1: Write the failing shell test**

```ts
import { mount } from '@vue/test-utils';
import { createPinia, setActivePinia } from 'pinia';
import AppShell from './AppShell.vue';
import { useUserStore } from '@/stores/user-store';

describe('AppShell', () => {
  it('renders the workbench shell with stable regions', () => {
    const pinia = createPinia();
    setActivePinia(pinia);
    useUserStore().setUser({
      id: '1',
      username: 'admin',
      nickname: 'Administrator',
      email: null,
      phone: null,
      roles: ['SUPER_ADMIN'],
    });

    const wrapper = mount(AppShell, {
      global: { plugins: [pinia], stubs: { RouterView: { template: '<div>page</div>' } } },
    });

    expect(wrapper.find('[data-testid="app-sidebar"]').exists()).toBe(true);
    expect(wrapper.find('[data-testid="app-header"]').exists()).toBe(true);
    expect(wrapper.find('[data-testid="app-main"]').exists()).toBe(true);
    expect(wrapper.find('[data-testid="current-user"]').text()).toContain('Administrator');
    expect(wrapper.find('[data-testid="logout-button"]').exists()).toBe(true);
  });
});
```

- [ ] **Step 2: Run the failing test**

```bash
cd frontend && pnpm test -- AppShell
```

Expected: fail because the stable region IDs are missing.

- [ ] **Step 3: Refine the shell**

Add the stable region IDs, improve spacing, elevation, and responsive behavior, and keep the existing permission-driven navigation.

- [ ] **Step 4: Run the test**

```bash
cd frontend && pnpm test -- AppShell
```

Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add frontend/src/layouts frontend/src/components/business/AppMenu.vue
git commit -m "feat: refine Meridian workbench shell"
```

---

## Task 2: Strengthen PageHeader and DataToolbar

**Files:**
- Modify: `frontend/src/components/business/PageHeader.vue`
- Modify: `frontend/src/components/business/DataToolbar.vue`
- Modify: `frontend/src/components/business/PageHeader.test.ts`
- Modify: `frontend/src/components/business/DataToolbar.test.ts`

**Interfaces:**
- `PageHeader` props:
  - `title: string`
  - `description?: string`
- `DataToolbar` props:
  - `search: string`
  - `loading?: boolean`
  - `placeholder?: string`
- `DataToolbar` emits:
  - `update:search`
  - `search`

- [ ] **Step 1: Write failing tests**

Add assertions for:
- PageHeader action slot
- DataToolbar filter slot
- accessible search label
- disabled state while loading

- [ ] **Step 2: Run the tests**

```bash
cd frontend && pnpm test -- PageHeader DataToolbar
```

Expected: fail.

- [ ] **Step 3: Implement the refinements**

Keep the current APIs, add stable slots, and improve spacing and focus styles.

- [ ] **Step 4: Run the tests**

```bash
cd frontend && pnpm test -- PageHeader DataToolbar
```

Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add frontend/src/components/business/PageHeader.vue frontend/src/components/business/DataToolbar.vue \
  frontend/src/components/business/PageHeader.test.ts frontend/src/components/business/DataToolbar.test.ts
git commit -m "feat: strengthen Meridian page header and toolbar"
```

---

## Task 3: Upgrade DataTable and PaginationBar

**Files:**
- Modify: `frontend/src/components/business/DataTable.vue`
- Modify: `frontend/src/components/business/PaginationBar.vue`
- Modify: `frontend/src/components/business/DataTable.test.ts`
- Modify: `frontend/src/components/business/PaginationBar.test.ts`

**Interfaces:**
- `DataTable` props:
  - `columns`
  - `rows`
  - `loading`
  - `error`
  - `empty`
  - `density?: 'comfortable' | 'compact'`
- `PaginationBar` props:
  - `page`
  - `size`
  - `total`
- `PaginationBar` emits:
  - `update:page`

- [ ] **Step 1: Write failing tests**

Add tests for:
- compact density
- table caption semantics
- sticky header
- pagination range text
- pagination keyboard focus

- [ ] **Step 2: Run the tests**

```bash
cd frontend && pnpm test -- DataTable PaginationBar
```

Expected: fail.

- [ ] **Step 3: Implement the upgrades**

Add density and accessibility improvements while preserving the current API.

- [ ] **Step 4: Run the tests**

```bash
cd frontend && pnpm test -- DataTable PaginationBar
```

Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add frontend/src/components/business/DataTable.vue frontend/src/components/business/PaginationBar.vue \
  frontend/src/components/business/DataTable.test.ts frontend/src/components/business/PaginationBar.test.ts
git commit -m "feat: upgrade Meridian data table and pagination"
```

---

## Task 4: Add Semantic Status and State Messages

**Files:**
- Modify: `frontend/src/components/business/StatusBadge.vue`
- Create: `frontend/src/components/business/StateMessage.vue`
- Modify: `frontend/src/components/business/StatusBadge.test.ts`
- Create: `frontend/src/components/business/StateMessage.test.ts`

**Interfaces:**
- `StatusBadge` props:
  - `status: number`
  - `label?: string`
  - `tone?: 'success' | 'warning' | 'danger' | 'neutral'`
- `StateMessage` props:
  - `state: 'loading' | 'empty' | 'error'`
  - `message: string`

- [ ] **Step 1: Write failing tests**

```ts
import { mount } from '@vue/test-utils';
import StateMessage from './StateMessage.vue';

describe('StateMessage', () => {
  it('renders loading, empty, and error states with semantics', () => {
    const loading = mount(StateMessage, {
      props: { state: 'loading', message: '正在加载' },
    });
    expect(loading.attributes('role')).toBe('status');
    expect(loading.text()).toContain('正在加载');

    const empty = mount(StateMessage, {
      props: { state: 'empty', message: '暂无数据' },
    });
    expect(empty.attributes('role')).toBe('status');
    expect(empty.text()).toContain('暂无数据');

    const error = mount(StateMessage, {
      props: { state: 'error', message: '加载失败' },
    });
    expect(error.attributes('role')).toBe('alert');
    expect(error.text()).toContain('加载失败');
  });
});
```

- [ ] **Step 2: Run the failing tests**

```bash
cd frontend && pnpm test -- StatusBadge StateMessage
```

Expected: fail.

- [ ] **Step 3: Implement semantic states**

Extend `StatusBadge` and add `StateMessage`.

- [ ] **Step 4: Run the tests**

```bash
cd frontend && pnpm test -- StatusBadge StateMessage
```

Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add frontend/src/components/business/StatusBadge.vue frontend/src/components/business/StatusBadge.test.ts \
  frontend/src/components/business/StateMessage.vue frontend/src/components/business/StateMessage.test.ts
git commit -m "feat: add Meridian semantic state components"
```

---

## Task 5: Add DetailDrawer and Refine Modal Primitives

**Files:**
- Modify: `frontend/src/components/business/FormDrawer.vue`
- Modify: `frontend/src/components/business/ConfirmDialog.vue`
- Create: `frontend/src/components/business/DetailDrawer.vue`
- Modify tests for both existing components
- Create: `frontend/src/components/business/DetailDrawer.test.ts`

**Interfaces:**
- `DetailDrawer` props:
  - `open: boolean`
  - `title: string`
  - `description?: string`
- `DetailDrawer` emits:
  - `close`
- Existing modal behavior remains unchanged.

- [ ] **Step 1: Write failing DetailDrawer tests**

Test:
- opens and closes
- renders title and description
- emits close
- traps focus
- restores focus

- [ ] **Step 2: Run the failing tests**

```bash
cd frontend && pnpm test -- DetailDrawer
```

Expected: fail.

- [ ] **Step 3: Implement DetailDrawer and refine existing modals**

Use the same modal behavior as `FormDrawer` and `ConfirmDialog`.

- [ ] **Step 4: Run the tests**

```bash
cd frontend && pnpm test -- DetailDrawer FormDrawer ConfirmDialog
```

Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add frontend/src/components/business/DetailDrawer.vue frontend/src/components/business/DetailDrawer.test.ts \
  frontend/src/components/business/FormDrawer.vue frontend/src/components/business/FormDrawer.test.ts \
  frontend/src/components/business/ConfirmDialog.vue frontend/src/components/business/ConfirmDialog.test.ts
git commit -m "feat: add Meridian detail drawer"
```

---

## Task 6: Add Unified Toast Feedback

**Files:**
- Create: `frontend/src/components/business/Toast.vue`
- Create: `frontend/src/components/business/ToastViewport.vue`
- Create: `frontend/src/lib/toast.ts`
- Create tests for the toast system

**Interfaces:**
- `Toast` props:
  - `title: string`
  - `description?: string`
  - `variant: 'success' | 'error' | 'info'`
- `ToastViewport` renders active toasts.
- `useToast()` exposes:
  - `success(title, description?)`
  - `error(title, description?)`
  - `info(title, description?)`
  - `dismiss(id)`

- [ ] **Step 1: Write failing toast tests**

Test:
- success/error/info variants
- auto dismissal
- manual dismissal
- accessible live region

- [ ] **Step 2: Run the failing tests**

```bash
cd frontend && pnpm test -- Toast
```

Expected: fail.

- [ ] **Step 3: Implement the toast system**

Create a Pinia-backed toast store and viewport.

- [ ] **Step 4: Run the tests**

```bash
cd frontend && pnpm test -- Toast
```

Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add frontend/src/components/business/Toast.vue frontend/src/components/business/ToastViewport.vue \
  frontend/src/lib/toast.ts frontend/src/components/business/Toast.test.ts
git commit -m "feat: add Meridian toast feedback"
```

---

## Task 7: Integrate the Design System Across Existing Pages

**Files:**
- Modify all existing management pages as needed
- Modify `frontend/src/modules/system/OperationLogPage.vue`
- Modify `frontend/src/modules/system/ConfigPage.vue`
- Modify `frontend/src/modules/profile/ProfilePage.vue`
- Modify related page tests

**Interfaces:**
- Existing pages continue to use their current APIs.
- Read-only detail views use `DetailDrawer`.
- Success and error feedback use the unified toast system.
- Loading, empty, and error states use `StateMessage`.

- [ ] **Step 1: Write failing integration tests**

Add assertions that:
- OperationLogPage uses `DetailDrawer`
- ConfigPage uses `StateMessage`
- ProfilePage uses toast feedback
- pages keep existing functional behavior

- [ ] **Step 2: Run the failing tests**

```bash
cd frontend && pnpm test -- ConfigPage OperationLogPage ProfilePage
```

Expected: fail.

- [ ] **Step 3: Integrate the components**

Replace ad hoc state markup with the new system components while keeping the current business logic.

- [ ] **Step 4: Run the page tests**

```bash
cd frontend && pnpm test -- ConfigPage OperationLogPage ProfilePage
```

Expected: pass.

- [ ] **Step 5: Commit**

```bash
git add frontend/src/modules frontend/src/components frontend/src/lib
git commit -m "feat: integrate Meridian workbench design system"
```

---

## Task 8: Document and Verify the Design System

**Files:**
- Create: `docs/workbench-design-system.md`
- Modify: `README.md`
- Modify existing design docs as needed

**Interfaces:**
- Produces usage guidance for every design-system component.
- Documents token semantics and accessibility rules.

- [ ] **Step 1: Write documentation**

Cover:
- token names
- component APIs
- state semantics
- accessibility requirements
- when to use drawers, dialogs, and toasts

- [ ] **Step 2: Run full frontend verification**

```bash
cd frontend && pnpm test && pnpm typecheck && pnpm build
```

- [ ] **Step 3: Commit**

```bash
git add README.md docs
git commit -m "docs: document Meridian workbench design system"
```

---

## Acceptance Checklist

- [ ] Design tokens cover spacing, type, elevation, focus, and state colors.
- [ ] AppShell has stable regions and improved responsive behavior.
- [ ] PageHeader and DataToolbar support actions and filters.
- [ ] DataTable and PaginationBar support density and accessibility.
- [ ] StatusBadge and StateMessage cover semantic states.
- [ ] DetailDrawer, FormDrawer, and ConfirmDialog share modal behavior.
- [ ] Toast feedback is unified.
- [ ] Existing pages use the design system.
- [ ] All frontend tests, typecheck, and build pass.
- [ ] Documentation is complete.

## Self-Review Result

- This plan preserves the existing UI instead of replacing it.
- It strengthens the current component system in place.
- It keeps accessibility and testing as first-class requirements.
- It avoids introducing a new UI framework.
