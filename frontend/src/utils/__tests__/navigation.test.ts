import { describe, it, expect } from 'vitest';
import { dashboardPath, safeNext } from '../navigation';
import { localInputToUtc } from '../format';

describe('navigation helpers', () => {
  it('builds role dashboards', () => {
    expect(dashboardPath('admin')).toBe('/admin/dashboard');
  });

  it('keeps same-origin next paths', () => {
    expect(safeNext('/join/ABC2345')).toBe('/join/ABC2345');
  });

  it('rejects off-site next values', () => {
    for (const bad of [null, '', 'https://evil.test', '//evil.test', '/\\evil.test', '/\t/evil.test']) {
      expect(safeNext(bad)).toBeNull();
    }
  });
});

describe('localInputToUtc', () => {
  it('converts local wall-clock time to UTC without a zone suffix', () => {
    const local = '2026-03-10T09:30';
    const out = localInputToUtc(local);
    expect(out).toMatch(/^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}$/);
    expect(new Date(`${out}Z`).getTime()).toBe(new Date(local).getTime());
  });

  it('returns empty for invalid input', () => {
    expect(localInputToUtc('')).toBe('');
  });
});
