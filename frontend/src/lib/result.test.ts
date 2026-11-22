import { describe, expect, it } from 'vitest';
import { unwrapRequiredResult, unwrapResult } from './result';

describe('unwrapResult', () => {
  it('returns data for successful result', () => {
    expect(unwrapResult({ code: 0, message: 'success', data: 'UP' })).toBe('UP');
  });

  it('returns null for successful no-data result', () => {
    expect(unwrapResult({ code: 0, message: 'success', data: null })).toBeNull();
  });

  it('rejects failed result', () => {
    expect(() => unwrapResult({ code: 'COMMON_0001', message: 'System error', data: null })).toThrow('System error');
  });
});

describe('unwrapRequiredResult', () => {
  it('returns required data for successful result', () => {
    expect(unwrapRequiredResult({ code: 0, message: 'success', data: 'UP' })).toBe('UP');
  });

  it('rejects successful result without data', () => {
    expect(() => unwrapRequiredResult({ code: 0, message: 'success', data: null })).toThrow('success');
  });
});
