let modalScrollLockCount = 0;

export function useModalScrollLock() {
  let acquired = false;

  function acquire() {
    if (acquired) {
      return;
    }

    acquired = true;
    modalScrollLockCount += 1;
    document.body.classList.add('overflow-hidden');
  }

  function release() {
    if (!acquired) {
      return;
    }

    acquired = false;
    modalScrollLockCount -= 1;
    if (modalScrollLockCount === 0) {
      document.body.classList.remove('overflow-hidden');
    }
  }

  return { acquire, release };
}

export function useModalFocus() {
  let restoreTarget: HTMLElement | null = null;

  function capture() {
    if (document.activeElement instanceof HTMLElement) {
      restoreTarget = document.activeElement;
    }
  }

  function focusContainer(container: HTMLElement | null) {
    if (!restoreTarget) {
      capture();
    }

    container?.focus();
  }

  function restore() {
    restoreTarget?.focus();
    restoreTarget = null;
  }

  return { capture, focusContainer, restore };
}

const focusableSelector = [
  'a[href]',
  'area[href]',
  'input:not([disabled])',
  'button:not([disabled])',
  'select:not([disabled])',
  'textarea:not([disabled])',
  'iframe',
  '[tabindex="0"]',
].join(',');

export function trapModalFocus(event: KeyboardEvent, container: HTMLElement | null) {
  if (event.key !== 'Tab' || !container) {
    return;
  }

  const focusableElements = Array.from(container.querySelectorAll<HTMLElement>(focusableSelector));
  if (focusableElements.length === 0) {
    event.preventDefault();
    container.focus();
    return;
  }

  const firstElement = focusableElements[0]!;
  const lastElement = focusableElements.at(-1)!;
  const activeElement = document.activeElement;
  const activeElementIsOutside = !(activeElement instanceof HTMLElement) || !container.contains(activeElement);

  if (event.shiftKey && (activeElement === firstElement || activeElementIsOutside)) {
    event.preventDefault();
    lastElement.focus();
    return;
  }

  if (!event.shiftKey && (activeElement === lastElement || activeElementIsOutside)) {
    event.preventDefault();
    firstElement.focus();
  }
}
