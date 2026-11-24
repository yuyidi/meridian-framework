# Meridian Workbench Design System

This document describes the Milestone 5 professional workbench design system. It builds on the existing Vue 3 and Tailwind foundation; it does not introduce another UI framework.

## Design principles

- Keep enterprise information density high without visual clutter.
- Use a calm neutral surface hierarchy with restrained semantic color.
- Make status, risk, and action semantics explicit.
- Keep motion and elevation subtle.
- Preserve keyboard focus, screen-reader semantics, and responsive behavior.
- Prefer reusable components over page-local styling.

## Design tokens

Tokens live in `frontend/src/styles/tokens.css`.

### Surfaces

- `--color-surface-base`
- `--color-surface-raised`
- `--color-surface-subtle`

### Text

- `--color-text-primary`
- `--color-text-secondary`
- `--color-text-tertiary`

### Borders and focus

- `--color-border-default`
- `--color-border-strong`
- `--color-border-focus`
- `--focus-ring`

### Semantic state

- Success: `--color-success`, `--color-success-subtle`
- Warning: `--color-warning`, `--color-warning-subtle`
- Danger: `--color-danger`, `--color-danger-subtle`
- Info: `--color-info`, `--color-info-subtle`

### Spacing

- `--space-1` through `--space-6`

### Typography

- `--font-size-caption`
- `--font-size-body`
- `--font-size-title`

### Elevation and radius

- `--shadow-card`
- `--shadow-raised`
- `--radius-card`
- `--radius-control`

## AppShell

`AppShell` provides:

- Stable sidebar, header, and main regions.
- Permission-aware navigation.
- Current-user display.
- Logout action.
- Global toast viewport.

Stable test IDs:

```text
app-sidebar
app-header
app-main
current-user
logout-button
```

## PageHeader

Use `PageHeader` for page identity.

Props:

```text
title: string
description?: string
```

Slots:

```text
action
```

Use the action slot for a primary page-level action.

## DataToolbar

Use `DataToolbar` for search and filters.

Props:

```text
search: string
loading?: boolean
placeholder?: string
```

Events:

```text
update:search
search
```

Slots:

```text
filters
action
```

The search input is disabled while `loading` is true.

## DataTable

Use `DataTable` for tabular data.

Props:

```text
columns: DataTableColumn[]
rows: Record<string, unknown>[]
loading?: boolean
error?: string
empty?: string
density?: 'comfortable' | 'compact'
caption?: string
```

Behavior:

- Scoped cell slots.
- Loading, empty, and error states.
- Accessible table caption.
- Sticky header.
- Comfortable and compact densities.

## PaginationBar

Use `PaginationBar` for pagination.

Props:

```text
page: number
size: number
total: number
```

Events:

```text
update:page
```

The summary uses the current page, total pages, and total record count.

## StatusBadge

Use `StatusBadge` for compact status semantics.

Props:

```text
status: number
label?: string
tone?: 'success' | 'warning' | 'danger' | 'info' | 'neutral'
```

Default behavior:

- `status === 1` renders the success tone.
- Other values render the neutral tone.

## StateMessage

Use `StateMessage` for page-level loading, empty, and error states.

Props:

```text
state: 'loading' | 'empty' | 'error'
message: string
```

Semantics:

- Loading and empty use `role="status"`.
- Error uses `role="alert"`.

## FormDrawer

Use `FormDrawer` for create/edit forms.

Props:

```text
open: boolean
title: string
saving?: boolean
formTestId?: string
```

Events:

```text
close
submit
```

Behavior:

- Focus trap.
- Escape and backdrop close.
- Focus restoration.
- Scroll lock.
- Submit and footer slots.

## DetailDrawer

Use `DetailDrawer` for read-only detail inspection.

Props:

```text
open: boolean
title: string
description?: string
```

Events:

```text
close
```

Behavior matches `FormDrawer` without a managed form.

## ConfirmDialog

Use `ConfirmDialog` for destructive or high-impact confirmation.

Props:

```text
open: boolean
title: string
description?: string
confirmText?: string
danger?: boolean
```

Events:

```text
cancel
confirm
```

## Toast

Use `useToast()` for transient feedback.

Methods:

```text
success(title, description?)
error(title, description?)
info(title, description?)
dismiss(id)
```

`ToastViewport` is mounted by `AppShell` and renders an accessible live region.

## Accessibility requirements

- Every interactive control must have a visible keyboard focus style.
- Drawers and dialogs must trap focus and restore focus on close.
- Loading and empty states use `role="status"`.
- Error states use `role="alert"`.
- Toasts use an `aria-live="polite"` viewport.
- Color is never the only status signal; text labels are required.
