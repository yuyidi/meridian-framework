import { describe, expect, it } from 'vitest';
import { unwrapResult } from './result';

describe('unwrapResult', () => {
  it('returns data for successful result', () => {
    expect(unwrapResult({ code: 0, message: 'success', data: 'UP' })).toBe('UP');
  });

  it('rejects failed result', () => {
    expect(() => unwrapResult({ code: 'COMMON_0001', message: 'System error', data: null })).toThrow('System error');
  });
});
