let csrfTokenCache: string | null = null;
let csrfInFlight: Promise<void> | null = null;
/** Bumped on clear so a slow, older token fetch cannot repopulate the cache. */
let csrfGeneration = 0;

export function setCsrfToken(token: string) {
  csrfTokenCache = token;
}

export function getCsrfToken(): string | null {
  if (csrfTokenCache) return csrfTokenCache;
  if (typeof document !== 'undefined') {
    const meta = document.querySelector('meta[name="csrf-token"]');
    if (meta) {
      const val = meta.getAttribute('content');
      if (val) return val;
    }
  }
  return null;
}

export function clearCsrfToken() {
  csrfTokenCache = null;
  csrfInFlight = null;
  csrfGeneration++;
}

export class ApiError extends Error {
  status: number;
  data: any;
  constructor(status: number, data: any) {
    // Backend error shape: { error: <code>, message: <human text>, fieldErrors?: { field: text } }
    const list = Array.isArray(data?.errors) ? data.errors.join(' ') : '';
    super(data?.message || list || data?.error || `Request failed with status ${status}`);
    this.status = status;
    this.data = data;
  }
}

async function readJson(res: Response): Promise<any> {
  const contentType = res.headers.get('content-type');
  if (contentType && contentType.includes('application/json')) {
    return res.json();
  }
  return null;
}

async function ensureCsrfToken(): Promise<void> {
  if (getCsrfToken()) return;
  if (!csrfInFlight) {
    const generation = csrfGeneration;
    const pending = (async () => {
      const res = await fetch('/api/auth/csrf', {
        method: 'GET',
        headers: { Accept: 'application/json' },
        credentials: 'include'
      });
      const data = await readJson(res);
      if (!res.ok || !data?.token) {
        throw new ApiError(res.status, data || { error: 'Could not get a security token. Please try again.' });
      }
      if (generation === csrfGeneration) csrfTokenCache = data.token;
    })().finally(() => {
      if (csrfInFlight === pending) csrfInFlight = null;
    });
    csrfInFlight = pending;
  }
  await csrfInFlight;
}

async function request<T = any>(path: string, options: RequestInit = {}, retried = false): Promise<T> {
  const method = (options.method || 'GET').toUpperCase();
  const mutating = method !== 'GET' && method !== 'HEAD';
  if (mutating) await ensureCsrfToken();

  const headers = new Headers(options.headers || {});
  headers.set('Accept', 'application/json');

  if (options.body && !(options.body instanceof FormData)) {
    headers.set('Content-Type', 'application/json');
  }

  const token = getCsrfToken();
  if (mutating && token) headers.set('X-CSRFToken', token);

  const res = await fetch(path, {
    ...options,
    headers,
    credentials: 'include'
  });

  if (res.status === 401 && !path.includes('/api/auth/login')) {
    if (typeof window !== 'undefined' && typeof window.dispatchEvent === 'function') {
      window.dispatchEvent(new CustomEvent('kyro:unauthorized'));
    }
    throw new ApiError(401, { error: 'Unauthorized' });
  }

  const data = await readJson(res);

  if (!res.ok) {
    if (mutating && !retried && res.status === 400 && data?.message === 'CSRF token invalid') {
      clearCsrfToken();
      return request<T>(path, options, true);
    }
    throw new ApiError(res.status, data || { error: res.statusText });
  }

  return data as T;
}

export const api = {
  get: <T = any>(path: string) => request<T>(path, { method: 'GET' }),
  post: <T = any>(path: string, body?: any) =>
    request<T>(path, {
      method: 'POST',
      body: body instanceof FormData ? body : JSON.stringify(body || {})
    }),
  put: <T = any>(path: string, body?: any) =>
    request<T>(path, {
      method: 'PUT',
      body: body instanceof FormData ? body : JSON.stringify(body || {})
    }),
  delete: <T = any>(path: string) => request<T>(path, { method: 'DELETE' })
};

export const authApi = {
  getMe: () => api.get('/api/auth/me'),
  login: (email: string, password: string) => api.post('/api/auth/login', { email, password }),
  register: (name: string, email: string, password: string, inviteCode: string) =>
    api.post('/api/auth/register', { name, email, inviteCode, password, confirmPassword: password }),
  logout: () => api.post('/api/auth/logout')
};

type Id = number | string;

/** Spring-side pagination envelope returned by every list endpoint. */
export interface Page<T> {
  content: T[];
  page: number;
  size: number;
  totalElements: number;
  totalPages: number;
}

const contentOf = <T = any>(p: Page<T>) => p.content;

export const studentApi = {
  listExams: () => api.get<Page<any>>('/api/student/exams?size=100').then(contentOf),
  getExam: (id: Id) => api.get(`/api/student/exams/${id}`),
  startExam: (id: Id) => api.post(`/api/student/exams/${id}/start`),
  getAttemptStatus: (id: Id) => api.get(`/api/student/exams/${id}/attempt/status`),
  saveAnswer: (examId: Id, questionId: Id, optionId: Id | null) =>
    api.post(`/api/student/exams/${examId}/attempt/answer`, { question_id: questionId, option_id: optionId }),
  submitExam: (id: Id) => api.post(`/api/student/exams/${id}/attempt/submit`),
  getExamResult: (id: Id) => api.get(`/api/student/exams/${id}/result`),
  listClassrooms: () => api.get('/api/student/classrooms'),
  joinClassroom: (code: string) => api.post(`/api/student/classrooms/join/${encodeURIComponent(code)}`)
};

export const teacherApi = {
  listExams: (page = 0) => api.get(`/api/teacher/exams?page=${page}`),
  getExam: (id: Id) => api.get(`/api/teacher/exams/${id}`),
  createExam: (data: any) => api.post('/api/teacher/exams', data),
  publishExam: (id: Id) => api.post(`/api/teacher/exams/${id}/publish`),
  closeExam: (id: Id) => api.post(`/api/teacher/exams/${id}/close`),
  releaseResults: (id: Id) => api.post(`/api/teacher/exams/${id}/release-results`),
  getResults: (id: Id, page = 0) =>
    api
      .get<Page<any>>(`/api/teacher/exams/${id}/results?page=${page}`)
      .then((p) => ({ attempts: p.content, total: p.totalElements })),
  listQuestions: (examId: Id) => api.get(`/api/teacher/exams/${examId}/questions`),
  addQuestion: (examId: Id, data: any) => api.post(`/api/teacher/exams/${examId}/questions`, data),
  importQuestionsPdf: (examId: Id, file: File) => {
    const formData = new FormData();
    formData.append('file', file);
    return api.post(`/api/teacher/exams/${examId}/questions/import-pdf`, formData);
  },
  moveQuestion: (examId: Id, questionId: Id, direction: 'up' | 'down') =>
    api.post(`/api/teacher/exams/${examId}/questions/${questionId}/move?direction=${direction}`),
  deleteQuestion: (examId: Id, questionId: Id) =>
    api.delete(`/api/teacher/exams/${examId}/questions/${questionId}`),
  listClassrooms: () => api.get<Page<any>>('/api/teacher/classrooms?size=100').then(contentOf),
  getClassroom: (id: Id) =>
    api
      .get<any>(`/api/teacher/classrooms/${id}?size=100`)
      .then((d) => ({ ...d.classroom, members: d.members, totalMembers: d.totalMembers })),
  createClassroom: (name: string, subject: string) => api.post('/api/teacher/classrooms', { name, subject }),
  regenerateCode: (id: Id) => api.post(`/api/teacher/classrooms/${id}/regenerate-code`),
  archiveClassroom: (id: Id) => api.post(`/api/teacher/classrooms/${id}/archive`),
  reactivateClassroom: (id: Id) => api.post(`/api/teacher/classrooms/${id}/reactivate`),
  addStudent: (classroomId: Id, email: string) =>
    api.post(`/api/teacher/classrooms/${classroomId}/students`, { email }),
  removeStudent: (classroomId: Id, studentId: Id) =>
    api.delete(`/api/teacher/classrooms/${classroomId}/students/${studentId}`),
  importCsv: (classroomId: Id, formData: FormData) =>
    api.post(`/api/teacher/classrooms/${classroomId}/bulk-add`, formData)
};
