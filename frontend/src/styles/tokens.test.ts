import { readFileSync } from 'node:fs';
import { resolve } from 'node:path';
import { describe, expect, it } from 'vitest';

const css = readFileSync(resolve(process.cwd(), 'src/styles/tokens.css'), 'utf8');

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
