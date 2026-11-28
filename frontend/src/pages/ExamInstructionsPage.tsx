import React, { useEffect, useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { studentApi } from '../api/client';
import type { StudentExamDetail } from '../api/types';
import { errorMessage, formatDateTime } from '../utils/format';

export const ExamInstructionsPage: React.FC = () => {
  const { id = '' } = useParams<{ id: string }>();
  const navigate = useNavigate();
  const [exam, setExam] = useState<StudentExamDetail | null>(null);
  const [error, setError] = useState<string | null>(null);
  const [starting, setStarting] = useState(false);

  useEffect(() => {
    let active = true;
    setExam(null);
    setError(null);
    studentApi
      .getExam(id)
      .then((res) => active && setExam(res))
      .catch((err: unknown) => active && setError(errorMessage(err, 'Could not load this examination')));
    return () => { active = false; };
  }, [id]);

  const start = async () => {
    setStarting(true);
    setError(null);
    try {
      await studentApi.startExam(id);
      navigate(`/student/exams/${id}/attempt`);
    } catch (err) {
      setError(errorMessage(err, 'Could not start the examination'));
      setStarting(false);
    }
  };

  if (!exam) {
    return error
      ? <div className="flash error" role="alert">{error}</div>
      : <div className="empty-state">Loading examination...</div>;
  }

  const status = exam.attempt?.status;
  const now = Date.now();
  const open = exam.status === 'published'
    && now >= new Date(exam.startsAt).getTime()
    && now <= new Date(exam.endsAt).getTime();

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>{exam.title}</h1>
          <p className="subtitle">{exam.subject || 'Examination instructions'}</p>
        </div>
        <Link to="/student/dashboard" className="button">Back</Link>
      </div>

      {error && <div className="flash error" role="alert">{error}</div>}

      <div className="stat-grid">
        <div className="stat-box"><div className="stat-value">{exam.durationMinutes}</div><div className="stat-label">Minutes</div></div>
        <div className="stat-box"><div className="stat-value">{exam.questions.length}</div><div className="stat-label">Questions</div></div>
        <div className="stat-box"><div className="stat-value">{exam.maxMarks}</div><div className="stat-label">Max marks</div></div>
        <div className="stat-box"><div className="stat-value">{exam.passingMarks}</div><div className="stat-label">Passing marks</div></div>
      </div>

      <div className="card">
        <p>Opens: {formatDateTime(exam.startsAt)}</p>
        <p>Closes: {formatDateTime(exam.endsAt)}</p>
        <p className="muted">
          You get one attempt. The timer starts when you press Start and keeps running if you leave the page.
          It never runs past the closing time.
        </p>
        <div className="action-row">
          {status === 'in_progress' ? (
            <Link className="button button-primary" to={`/student/exams/${id}/attempt`}>Resume attempt</Link>
          ) : status ? (
            <Link className="button button-primary" to={`/student/exams/${id}/result`}>View result</Link>
          ) : open ? (
            <button type="button" className="button button-primary" onClick={start} disabled={starting}>
              {starting ? 'Starting...' : 'Start examination'}
            </button>
          ) : (
            <span className="muted">This examination is not open for attempts right now.</span>
          )}
        </div>
      </div>
    </div>
  );
};
