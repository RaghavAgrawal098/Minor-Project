export type Role = 'student' | 'teacher' | 'admin';

export function dashboardPath(role: Role): string {
  return `/${role}/dashboard`;
}

/** Accepts only same-origin paths, so `?next=` cannot be used as an open redirect. */
export function safeNext(next: string | null): string | null {
  if (!next || !next.startsWith('/') || next.startsWith('//')) return null;
  // Browsers treat "\" like "/" and strip tabs/newlines while parsing URLs.
  if (/[\\\u0000-\u001f]/.test(next)) return null;
  return next;
}
