import { describe, it, expect, vi, beforeEach } from 'vitest';
import { api, studentApi, teacherApi, setCsrfToken, getCsrfToken, clearCsrfToken, ApiError } from '../client';

describe('API Client', () => {
  beforeEach(() => {
    vi.restoreAllMocks();
    vi.unstubAllGlobals();
    clearCsrfToken();
  });

  const reply = (status: number, body: unknown) => ({
    ok: status < 400,
    status,
    statusText: '',
    headers: new Headers({ 'content-type': 'application/json' }),
    json: async () => body
  });
  const csrfFailure = () => reply(400, { error: 'Bad Request', message: 'CSRF token invalid' });
  const urls = (mock: ReturnType<typeof vi.fn>) => mock.mock.calls.map((c) => c[0]);
  const sentToken = (mock: ReturnType<typeof vi.fn>, call: number) =>
    (mock.mock.calls[call][1].headers as Headers).get('X-CSRFToken');

  it('fetches the CSRF token once before non-GET requests and caches it', async () => {
    const mock = vi.fn(async (url: string) =>
      url === '/api/auth/csrf' ? reply(200, { token: 'fresh' }) : reply(200, {}));
    vi.stubGlobal('fetch', mock);

    await Promise.all([api.post('/api/a'), api.delete('/api/b')]);
    await api.post('/api/c');

    expect(urls(mock)).toEqual(['/api/auth/csrf', '/api/a', '/api/b', '/api/c']);
    expect(sentToken(mock, 3)).toBe('fresh');
  });

  it('does not fetch a token for GET requests', async () => {
    const mock = vi.fn().mockResolvedValue(reply(200, []));
    vi.stubGlobal('fetch', mock);
    await api.get('/api/student/exams');
    expect(urls(mock)).toEqual(['/api/student/exams']);
  });

  it('refreshes the token and retries once after a CSRF failure', async () => {
    setCsrfToken('stale');
    const mock = vi.fn()
      .mockResolvedValueOnce(csrfFailure())
      .mockResolvedValueOnce(reply(200, { token: 'new' }))
      .mockResolvedValueOnce(reply(200, { ok: 1 }));
    vi.stubGlobal('fetch', mock);

    await expect(api.post('/api/x', { a: 1 })).resolves.toEqual({ ok: 1 });
    expect(urls(mock)).toEqual(['/api/x', '/api/auth/csrf', '/api/x']);
    expect(sentToken(mock, 2)).toBe('new');
    expect(mock.mock.calls[2][1].body).toBe('{"a":1}');
  });

  it('gives up after one CSRF retry', async () => {
    setCsrfToken('stale');
    const mock = vi.fn(async (url: string) =>
      url === '/api/auth/csrf' ? reply(200, { token: 'still-bad' }) : csrfFailure());
    vi.stubGlobal('fetch', mock);

    await expect(api.post('/api/x')).rejects.toThrow(ApiError);
    expect(mock).toHaveBeenCalledTimes(3);
  });

  it('does not send the request when no token can be fetched', async () => {
    const mock = vi.fn().mockResolvedValue(reply(500, { error: 'CSRF token unavailable.' }));
    vi.stubGlobal('fetch', mock);
    await expect(api.post('/api/x')).rejects.toThrow('CSRF token unavailable.');
    expect(urls(mock)).toEqual(['/api/auth/csrf']);
  });

  it('clearCsrfToken drops the cached token', () => {
    setCsrfToken('abc');
    clearCsrfToken();
    expect(getCsrfToken()).toBeNull();
  });

  it('shows the backend errors list as the message', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(reply(400, { errors: ['One.', 'Two.'] })));
    await expect(api.get('/api/x')).rejects.toThrow('One. Two.');
  });

  it('prefers the backend message field and sends invite codes on register', async () => {
    vi.stubGlobal('fetch', vi.fn().mockResolvedValue(reply(409, { error: 'conflict', message: 'Email already registered.' })));
    await expect(api.get('/api/x')).rejects.toThrow('Email already registered.');

    setCsrfToken('t');
    const mock = vi.fn().mockResolvedValue(reply(201, { message: 'Check your email.' }));
    vi.stubGlobal('fetch', mock);
    const { authApi } = await import('../client');
    await expect(authApi.register('A', 'a@b.c', 'pw', 'CODE1')).resolves.toEqual({ message: 'Check your email.' });
    const body = JSON.parse(mock.mock.calls[0][1].body);
    expect(body).toMatchObject({ inviteCode: 'CODE1', confirmPassword: 'pw' });
    expect(body.role).toBeUndefined();
  });

  it('matches the backend contract for status, save-answer, move and CSV upload', async () => {
    setCsrfToken('t');
    const mock = vi.fn().mockResolvedValue(reply(200, {}));
    vi.stubGlobal('fetch', mock);
    const form = new FormData();

    await studentApi.getAttemptStatus(5);
    await studentApi.saveAnswer(5, 7, null);
    await teacherApi.moveQuestion(1, 2, 'up');
    await teacherApi.importCsv(3, form);

    expect(urls(mock)).toEqual([
      '/api/student/exams/5/attempt/status',
      '/api/student/exams/5/attempt/answer',
      '/api/teacher/exams/1/questions/2/move?direction=up',
      '/api/teacher/classrooms/3/bulk-add'
    ]);
    expect(JSON.parse(mock.mock.calls[1][1].body)).toEqual({ question_id: 7, option_id: null });
    expect(mock.mock.calls[3][1].body).toBe(form);
    expect((mock.mock.calls[3][1].headers as Headers).has('Content-Type')).toBe(false);
  });

  it('stores and retrieves CSRF token correctly', () => {
    setCsrfToken('mock-csrf-token-12345');
    expect(getCsrfToken()).toBe('mock-csrf-token-12345');
  });

  it('attaches X-CSRFToken header to outgoing requests', async () => {
    setCsrfToken('test-csrf-value');

    const mockFetch = vi.fn().mockResolvedValue({
      ok: true,
      status: 200,
      headers: new Headers({ 'content-type': 'application/json' }),
      json: async () => ({ success: true })
    });
    vi.stubGlobal('fetch', mockFetch);

    await api.post('/api/test', { data: 'sample' });

    expect(mockFetch).toHaveBeenCalledTimes(1);
    const [, options] = mockFetch.mock.calls[0];
    const headers = options.headers as Headers;
    expect(headers.get('X-CSRFToken')).toBe('test-csrf-value');
    expect(headers.get('Content-Type')).toBe('application/json');
  });

  it('dispatches kyro:unauthorized event on 401 response', async () => {
    const mockFetch = vi.fn().mockResolvedValue({
      ok: false,
      status: 401,
      statusText: 'Unauthorized',
      headers: new Headers({ 'content-type': 'application/json' }),
      json: async () => ({ error: 'Unauthorized' })
    });
    vi.stubGlobal('fetch', mockFetch);

    let eventDispatched = false;
    vi.stubGlobal('window', {
      dispatchEvent: vi.fn((event: Event) => {
        if (event.type === 'kyro:unauthorized') {
          eventDispatched = true;
        }
        return true;
      })
    });

    await expect(api.get('/api/protected')).rejects.toThrow(ApiError);
    expect(eventDispatched).toBe(true);

    vi.unstubAllGlobals();
  });
});
