import React, { useCallback, useEffect, useRef, useState } from 'react';
import { useNavigate, useParams, Link } from 'react-router-dom';
import { ApiError, studentApi } from '../api/client';
import type { Question, StudentExamDetail } from '../api/types';
import { errorMessage } from '../utils/format';
import { computeServerSkew, computeRemainingSeconds, formatTimeRemaining, SerializedSaveQueue } from '../utils/examTimer';

const STATUS_POLL_MS = 25000;
const SUBMIT_RETRY_MS = 5000;

export const ExamAttemptPage: React.FC = () => {
  const { id = '' } = useParams<{ id: string }>();
  // Remount per exam so no timer, queue or answer state leaks between attempts.
  return <Attempt key={id} id={id} />;
};

const Attempt: React.FC<{ id: string }> = ({ id }) => {
  const navigate = useNavigate();
  const [questions, setQuestions] = useState<Question[]>([]);
  const [answers, setAnswers] = useState<Record<number, number | null>>({});
  const [idx, setIdx] = useState(0);
  const [seconds, setSeconds] = useState<number | null>(null);
  const [pending, setPending] = useState(0);
  const [unsaved, setUnsaved] = useState<number[]>([]);
  const [touched, setTouched] = useState(false);
  const [submitting, setSubmitting] = useState(false);
  const [error, setError] = useState<string | null>(null);

  const queueRef = useRef(new SerializedSaveQueue());
  const answersRef = useRef<Record<number, number | null>>({});
  const unsavedRef = useRef(new Set<number>());
  const skewRef = useRef(0);
  const deadlineRef = useRef('');
  const submittingRef = useRef(false);
  const lastAutoSubmitRef = useRef(0);

  const toResult = useCallback(
    () => navigate(`/student/exams/${id}/result`, { replace: true }),
    [id, navigate]
  );

  // Loading never starts an attempt: that only happens from the instructions page.
  useEffect(() => {
    let active = true;
    studentApi
      .getExam(id)
      .then((exam: StudentExamDetail) => {
        if (!active) return;
        const attempt = exam.attempt;
        if (!attempt) {
          navigate(`/student/exams/${id}`, { replace: true });
          return;
        }
        if (attempt.status !== 'in_progress') {
          toResult();
          return;
        }
        const saved: Record<number, number> = {};
        Object.entries(exam.answers || {}).forEach(([q, o]) => { saved[Number(q)] = o; });
        answersRef.current = saved;
        setAnswers(saved);
        setQuestions(exam.questions);
        skewRef.current = computeServerSkew(attempt.serverTime);
        deadlineRef.current = attempt.deadlineAt;
        setSeconds(computeRemainingSeconds(attempt.deadlineAt, skewRef.current));
      })
      .catch((err: unknown) => active && setError(errorMessage(err, 'Could not load your attempt')));
    return () => { active = false; };
  }, [id, navigate, toResult]);

  const save = useCallback((questionId: number) => {
    setTouched(true);
    setPending((n) => n + 1);
    return queueRef.current
      .enqueue(async () => {
        // Read at send time so the newest selection always wins.
        await studentApi.saveAnswer(id, questionId, answersRef.current[questionId] ?? null);
      })
      .then(() => { unsavedRef.current.delete(questionId); })
      .catch(async (err: unknown) => {
        unsavedRef.current.add(questionId);
        if (err instanceof ApiError && err.status === 400) {
          const st = await studentApi.getAttemptStatus(id).catch(() => null);
          if (st && st.status !== 'in_progress') toResult();
        }
      })
      .finally(() => {
        setUnsaved([...unsavedRef.current]);
        setPending((n) => n - 1);
      });
  }, [id, toResult]);

  const submit = useCallback(async (timedOut: boolean) => {
    if (submittingRef.current) return;
    submittingRef.current = true;
    setSubmitting(true);
    setError(null);
    try {
      await queueRef.current.flush();
      if (!timedOut) {
        await Promise.all([...unsavedRef.current].map(save));
        if (unsavedRef.current.size > 0 &&
            !window.confirm('Some answers could not be saved and will not be counted. Submit anyway?')) {
          submittingRef.current = false;
          setSubmitting(false);
          return;
        }
      }
      await studentApi.submitExam(id);
      toResult();
    } catch (err) {
      submittingRef.current = false;
      setSubmitting(false);
      setError(errorMessage(err, 'Submission failed. Check your connection and try again.'));
    }
  }, [id, save, toResult]);

  useEffect(() => {
    const tick = setInterval(() => {
      if (!deadlineRef.current) return;
      const remaining = computeRemainingSeconds(deadlineRef.current, skewRef.current);
      setSeconds(remaining);
      if (remaining <= 0 && Date.now() - lastAutoSubmitRef.current >= SUBMIT_RETRY_MS) {
        lastAutoSubmitRef.current = Date.now();
        submit(true);
      }
    }, 1000);
    const poll = setInterval(async () => {
      if (!deadlineRef.current || submittingRef.current) return;
      const st = await studentApi.getAttemptStatus(id).catch(() => null);
      if (!st) return;
      if (st.status !== 'in_progress') {
        toResult();
        return;
      }
      deadlineRef.current = st.deadlineAt;
      skewRef.current = computeServerSkew(st.serverTime);
    }, STATUS_POLL_MS);
    return () => { clearInterval(tick); clearInterval(poll); };
  }, [id, submit, toResult]);

  const hasUnsaved = pending > 0 || unsaved.length > 0;
  useEffect(() => {
    if (!hasUnsaved) return;
    const warn = (e: BeforeUnloadEvent) => { e.preventDefault(); e.returnValue = ''; };
    window.addEventListener('beforeunload', warn);
    return () => window.removeEventListener('beforeunload', warn);
  }, [hasUnsaved]);

  const choose = (questionId: number, optionId: number | null) => {
    answersRef.current = { ...answersRef.current, [questionId]: optionId };
    setAnswers(answersRef.current);
    save(questionId);
  };

  const manualSubmit = () => {
    if (window.confirm('Submit your examination? You cannot change answers afterwards.')) submit(false);
  };

  if (seconds === null) {
    return error ? (
      <div>
        <div className="flash error" role="alert">{error}</div>
        <Link className="button" to="/student/dashboard">Back to dashboard</Link>
      </div>
    ) : <div className="empty-state">Loading examination attempt...</div>;
  }

  const q = questions[idx];
  const locked = submitting || seconds <= 0;

  return (
    <div>
      {error && <div className="flash error" role="alert">{error}</div>}
      <div className="attempt-layout">
        <div>
          {q ? (
            <div className="question-card">
              <div className="question-meta">
                Question {idx + 1} of {questions.length} · {q.marks} marks
              </div>
              <p className="question-text">{q.text}</p>
              {q.options.map((opt) => (
                <label key={opt.id} className="option-choice">
                  <input
                    type="radio"
                    name={`q-${q.id}`}
                    checked={answers[q.id] === opt.id}
                    disabled={locked}
                    onChange={() => choose(q.id, opt.id)}
                  />
                  <span>{opt.text}</span>
                </label>
              ))}
              <div className="attempt-nav-buttons">
                <button type="button" disabled={idx === 0} onClick={() => setIdx(idx - 1)} className="button button-secondary">Previous</button>
                <button type="button" disabled={locked || answers[q.id] == null} onClick={() => choose(q.id, null)} className="button button-secondary">Clear answer</button>
                <button type="button" disabled={idx >= questions.length - 1} onClick={() => setIdx(idx + 1)} className="button button-secondary">Next</button>
              </div>
              <div className="question-nav">
                {questions.map((item, i) => (
                  <button
                    type="button"
                    key={item.id}
                    aria-label={`Go to question ${i + 1}`}
                    className={`${i === idx ? 'current' : ''} ${answers[item.id] != null ? 'answered' : ''}`}
                    onClick={() => setIdx(i)}
                  >
                    {i + 1}
                  </button>
                ))}
              </div>
            </div>
          ) : <div className="empty-state">No questions found.</div>}
        </div>
        <div className="attempt-timer">
          <div className="muted">Time Remaining</div>
          <div className={`time-remaining ${seconds < 120 ? 'low-time' : ''}`}>{formatTimeRemaining(seconds)}</div>
          <div className={`save-status ${pending ? '' : unsaved.length ? 'error' : 'saved'}`} aria-live="polite">
            {pending > 0 ? 'Saving...' : unsaved.length > 0 ? `⚠ ${unsaved.length} not saved` : touched ? '✓ Answers saved' : ''}
          </div>
          {pending === 0 && unsaved.length > 0 && !locked && (
            <button type="button" className="button" onClick={() => unsaved.forEach(save)}>Retry save</button>
          )}
          <button type="button" onClick={manualSubmit} disabled={submitting} className="button button-primary block">
            {submitting ? 'Submitting...' : 'Finish & Submit'}
          </button>
        </div>
      </div>
    </div>
  );
};
