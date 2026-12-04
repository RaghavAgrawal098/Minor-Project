import React, { useCallback, useEffect, useRef, useState } from 'react';
import { Link, useParams } from 'react-router-dom';
import { teacherApi } from '../api/client';
import type { PdfImportResult, ResultRow, TeacherExam, TeacherQuestion } from '../api/types';
import { Pager } from '../components/Pager';
import { QuestionAddForm } from '../components/QuestionAddForm';
import { errorMessage, formatDateTime, statusLabel } from '../utils/format';

const RESULTS_PAGE_SIZE = 50;

const VISIBILITY_LABEL = {
  immediate: 'immediately after submitting',
  after_end: 'after the exam closes',
  manual: 'when released by the teacher'
};

export const ExamDetailPage: React.FC = () => {
  const { id = '' } = useParams<{ id: string }>();
  return <ExamDetail key={id} id={id} />;
};

const ExamDetail: React.FC<{ id: string }> = ({ id }) => {
  const [exam, setExam] = useState<TeacherExam | null>(null);
  const [questions, setQuestions] = useState<TeacherQuestion[]>([]);
  const [rows, setRows] = useState<ResultRow[]>([]);
  const [total, setTotal] = useState(0);
  const [page, setPage] = useState(0);
  const [busy, setBusy] = useState(false);
  const [msg, setMsg] = useState<{ type: 'error' | 'success'; text: string } | null>(null);
  const [pdfBusy, setPdfBusy] = useState(false);
  const [pdfResult, setPdfResult] = useState<PdfImportResult | null>(null);
  const fileInputRef = useRef<HTMLInputElement>(null);

  const loadExam = useCallback(async () => {
    const [e, q] = await Promise.all([teacherApi.getExam(id), teacherApi.listQuestions(id)]);
    setExam(e);
    setQuestions(q);
  }, [id]);

  const loadResults = useCallback(async () => {
    const res = await teacherApi.getResults(id, page);
    setRows(res.attempts);
    setTotal(res.total);
  }, [id, page]);

  const fail = (err: unknown, fallback: string) => setMsg({ type: 'error', text: errorMessage(err, fallback) });

  useEffect(() => {
    loadExam().catch((err) => fail(err, 'Could not load the examination'));
  }, [loadExam]);

  useEffect(() => {
    loadResults().catch((err) => fail(err, 'Could not load results'));
  }, [loadResults]);

  /** Runs a change, then reloads. Returns whether the change itself succeeded. */
  const run = async (action: () => Promise<unknown>, success: string): Promise<boolean> => {
    setBusy(true);
    setMsg(null);
    try {
      await action();
    } catch (err) {
      fail(err, 'The action failed');
      setBusy(false);
      return false;
    }
    setMsg(success ? { type: 'success', text: success } : null);
    try {
      await loadExam();
    } catch (err) {
      fail(err, 'Saved, but the page could not be refreshed');
    }
    setBusy(false);
    return true;
  };

  const confirmRun = (question: string, action: () => Promise<unknown>, success: string) => {
    if (window.confirm(question)) run(action, success);
  };

  const handlePdfSelected = async (e: React.ChangeEvent<HTMLInputElement>) => {
    const file = e.target.files?.[0];
    if (fileInputRef.current) fileInputRef.current.value = '';
    if (!file) return;

    setPdfBusy(true);
    setMsg(null);
    setPdfResult(null);
    try {
      const result: PdfImportResult = await teacherApi.importQuestionsPdf(id, file);
      setPdfResult(result);
      if (result.addedCount > 0) {
        setMsg({ type: 'success', text: `Added ${result.addedCount} question${result.addedCount === 1 ? '' : 's'} from the PDF.` });
      } else {
        setMsg({ type: 'error', text: 'No valid questions could be added from that PDF.' });
      }
      await loadExam();
    } catch (err) {
      fail(err, 'Could not import questions from that PDF');
    }
    setPdfBusy(false);
  };

  if (!exam) {
    return msg
      ? <div className="flash error" role="alert">{msg.text}</div>
      : <div className="empty-state">Loading examination...</div>;
  }

  const draft = exam.status === 'draft';

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>{exam.title} <span className={`pill pill-${exam.status}`}>{exam.status}</span></h1>
          <p className="subtitle">{exam.subject || 'Examination'}</p>
        </div>
        <Link to="/teacher/dashboard" className="button">Back</Link>
      </div>

      {msg && <div className={`flash ${msg.type}`} role="alert">{msg.text}</div>}

      <div className="card">
        {exam.description && <p className="pre">{exam.description}</p>}
        <p>Opens: {formatDateTime(exam.startsAt)} · Closes: {formatDateTime(exam.endsAt)}</p>
        <p>
          {exam.durationMinutes} minutes · {exam.maxMarks} marks · pass at {exam.passingMarks}
          {exam.negativeMarkingEnabled && ` · −${exam.negativeMarkValue} per wrong answer`}
        </p>
        <p className="muted">
          Results visible {VISIBILITY_LABEL[exam.resultVisibility]}
          {exam.resultVisibility === 'manual' && exam.resultsReleased && ' (released)'}
        </p>
        <div className="action-row">
          {draft && (
            <button type="button" className="button button-primary" disabled={busy || questions.length === 0}
              onClick={() => confirmRun('Publish this exam? Questions can no longer be changed.', () => teacherApi.publishExam(id), 'Examination published.')}>
              Publish
            </button>
          )}
          {exam.status === 'published' && (
            <button type="button" className="button button-danger" disabled={busy}
              onClick={() => confirmRun('Close this exam to new attempts?', () => teacherApi.closeExam(id), 'Examination closed.')}>
              Close exam
            </button>
          )}
          {!draft && exam.resultVisibility === 'manual' && !exam.resultsReleased && (
            <button type="button" className="button" disabled={busy}
              onClick={() => confirmRun('Release results to students?', () => teacherApi.releaseResults(id), 'Results released.')}>
              Release results
            </button>
          )}
        </div>
      </div>

      <h2 className="section-spacer">Questions ({questions.length})</h2>
      {questions.length === 0 && <div className="empty-state">No questions yet.</div>}
      {questions.map((q, i) => (
        <div className="review-row" key={q.id}>
          <div className="muted">Question {i + 1} · {q.marks} marks</div>
          <p className="question-text">{q.text}</p>
          {q.options.map((o) => (
            <div key={o.id} className={`review-option ${o.correct ? 'correct' : ''}`}>
              {o.correct ? '✓ ' : ''}{o.text}
            </div>
          ))}
          {draft && (
            <div className="action-row">
              <button type="button" className="button" disabled={busy || i === 0}
                onClick={() => run(() => teacherApi.moveQuestion(id, q.id, 'up'), '')}>Move up</button>
              <button type="button" className="button" disabled={busy || i === questions.length - 1}
                onClick={() => run(() => teacherApi.moveQuestion(id, q.id, 'down'), '')}>Move down</button>
              <button type="button" className="button button-danger" disabled={busy}
                onClick={() => confirmRun('Delete this question?', () => teacherApi.deleteQuestion(id, q.id), 'Question deleted.')}>Delete</button>
            </div>
          )}
        </div>
      ))}

      {draft && (
        <div className="card section-spacer">
          <h3>Upload questions from a PDF</h3>
          <p className="muted">
            Each question should start with a number ("1."), each option with a letter ("A)"), and the
            correct option should carry a "*" (leading or trailing). Example:
          </p>
          <pre className="pre">{`1. What is the capital of France?\nA) London\nB) Paris *\nC) Berlin\nD) Madrid\nMarks: 2`}</pre>
          <input
            ref={fileInputRef}
            type="file"
            accept="application/pdf"
            disabled={pdfBusy || busy}
            onChange={handlePdfSelected}
          />
          {pdfBusy && <p className="muted">Reading PDF and adding questions...</p>}
          {pdfResult && pdfResult.skipped.length > 0 && (
            <div className="flash error section-spacer">
              <p>{pdfResult.skipped.length} question{pdfResult.skipped.length === 1 ? '' : 's'} could not be added:</p>
              <ul>
                {pdfResult.skipped.map((s, i) => (
                  <li key={i}>Line {s.line} ("{s.question}"): {s.reason}</li>
                ))}
              </ul>
            </div>
          )}
        </div>
      )}

      {draft && (
        <QuestionAddForm busy={busy} onAdd={(data) => run(() => teacherApi.addQuestion(id, data), 'Question added.')} />
      )}

      {!draft && (
        <>
          <div className="page-header section-spacer">
            <h2>Results ({total})</h2>
            <button type="button" className="button" onClick={() => loadResults().catch((err) => fail(err, 'Could not load results'))}>
              Refresh
            </button>
          </div>
          {rows.length === 0 ? (
            <div className="empty-state">No attempts yet.</div>
          ) : (
            <div className="exam-table-wrap">
              <table className="exam-table">
                <thead><tr><th>Student</th><th>Email</th><th>Status</th><th>Score</th><th>Percentage</th><th>Result</th></tr></thead>
                <tbody>
                  {rows.map((r) => {
                    const done = r.status !== 'in_progress';
                    return (
                      <tr key={r.studentEmail}>
                        <td>{r.studentName}</td>
                        <td>{r.studentEmail}</td>
                        <td>{statusLabel(r.status)}</td>
                        <td>{done ? r.score : '—'}</td>
                        <td>{done ? `${r.percentage}%` : '—'}</td>
                        <td>{done ? (r.passed ? 'Passed' : 'Not passed') : '—'}</td>
                      </tr>
                    );
                  })}
                </tbody>
              </table>
            </div>
          )}
          <Pager page={page} totalPages={Math.ceil(total / RESULTS_PAGE_SIZE)} onChange={setPage} />
        </>
      )}
    </div>
  );
};
