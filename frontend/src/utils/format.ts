export function formatDateTime(iso: string): string {
  const d = new Date(iso);
  return isNaN(d.getTime()) ? '—' : d.toLocaleString();
}

/**
 * `<input type="datetime-local">` gives wall-clock time in the browser's zone;
 * the backend reads the value as UTC.
 */
export function localInputToUtc(value: string): string {
  const d = new Date(value);
  return isNaN(d.getTime()) ? '' : d.toISOString().slice(0, 16);
}

export function errorMessage(err: unknown, fallback: string): string {
  return err instanceof Error && err.message ? err.message : fallback;
}

export function statusLabel(status: string): string {
  return status.replace(/_/g, ' ');
}
