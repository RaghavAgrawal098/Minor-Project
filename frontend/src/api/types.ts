export type ExamStatus = 'draft' | 'published' | 'closed';
export type AttemptStatus = 'in_progress' | 'submitted' | 'expired';
export type ResultVisibility = 'immediate' | 'after_end' | 'manual';

export interface Exam {
  id: number;
  title: string;
  subject: string;
  status: ExamStatus;
  durationMinutes: number;
  maxMarks: number;
  passingMarks: number;
  startsAt: string;
  endsAt: string;
}

export interface TeacherExam extends Exam {
  description: string;
  negativeMarkingEnabled: boolean;
  negativeMarkValue: number;
  resultVisibility: ResultVisibility;
  resultsReleased: boolean;
  questionsCount: number;
  classroomId: number | null;
}

export interface StudentExam extends Exam {
  attemptStatus: AttemptStatus | null;
  open: boolean;
}

export interface Attempt {
  id: number;
  status: AttemptStatus;
  startedAt: string;
  deadlineAt: string;
  serverTime: string;
  score?: number;
  percentage?: number;
  passed?: boolean;
}

export interface Question {
  id: number;
  text: string;
  marks: number;
  options: { id: number; text: string }[];
}

export interface StudentExamDetail extends Exam {
  attempt: Attempt | null;
  questions: Question[];
  questionsCount: number;
  answers?: Record<string, number>;
}

export interface TeacherQuestion {
  id: number;
  text: string;
  marks: number;
  orderIndex: number;
  options: { id: number; text: string; correct: boolean }[];
}

export interface ResultRow {
  studentName: string;
  studentEmail: string;
  status: AttemptStatus;
  score: number | '';
  percentage: number | '';
  passed: boolean;
}

export interface Classroom {
  id: number;
  name: string;
  subject: string;
  joinCode: string;
  active: boolean;
  studentCount: number;
}

export interface ClassroomDetail extends Classroom {
  members: { studentId: number; name: string; email: string; addedBy: string; joinedAt: string }[];
}

export interface StudentClassroom {
  classroomId: number;
  name: string;
  subject: string;
  teacher: string;
  joinedAt: string;
}

export interface PdfImportResult {
  addedCount: number;
  skipped: { line: number; question: string; reason: string }[];
}
