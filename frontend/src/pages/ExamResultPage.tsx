import React, { useEffect, useState } from 'react';
import { useParams, Link } from 'react-router-dom';
import { studentApi } from '../api/client';
import type { Attempt } from '../api/types';
import { errorMessage, formatDateTime, statusLabel } from '../utils/format';

interface ResultData {
  visible: boolean;
  attempt: Attempt;
}

export const ExamResultPage: React.FC = () => {
  const { id = '' } = useParams<{ id: string }>();
  const [data, setData] = useState<ResultData | null>(null);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    setData(null);
    setErrorMsg(null);
    studentApi
      .getExamResult(id)
      .then((res) => active && setData(res))
      .catch((err: unknown) => active && setErrorMsg(errorMessage(err, 'Could not fetch examination results')));
    return () => { active = false; };
  }, [id]);

  if (!data && !errorMsg) return <div className="empty-state">Loading your results...</div>;

  const attempt = data?.attempt;
  const inProgress = attempt?.status === 'in_progress';

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>Assessment Summary</h1>
          <p className="subtitle">Score report and attempt details</p>
        </div>
        <Link to="/student/dashboard" className="button">Return to Dashboard</Link>
      </div>

      {errorMsg && <div className="flash error" role="alert">{errorMsg}</div>}

      {inProgress && (
        <div className="empty-state">
          <p>Your attempt is still in progress.</p>
          <div className="action-row center">
            <Link className="button button-primary" to={`/student/exams/${id}/attempt`}>Resume attempt</Link>
          </div>
        </div>
      )}

      {data && attempt && !inProgress && !data.visible && (
        <div className="card">
          <h2>Results Pending</h2>
          <p className="muted">
            Your {statusLabel(attempt.status)} attempt has been recorded. Marks will appear here once they are made
            available.
          </p>
          <span className="pill pill-draft">Pending Release</span>
        </div>
      )}

      {data && attempt && !inProgress && data.visible && (
        <div className="card">
          <span className={`pill ${attempt.passed ? 'pill-active' : 'pill-closed'}`}>
            {attempt.passed ? 'Passed' : 'Not passed'}
          </span>
          <div className="stat-grid">
            <div className="stat-box"><div className="stat-value">{attempt.score}</div><div className="stat-label">Total Score</div></div>
            <div className="stat-box"><div className="stat-value">{attempt.percentage}%</div><div className="stat-label">Percentage</div></div>
            <div className="stat-box"><div className="stat-value">{statusLabel(attempt.status)}</div><div className="stat-label">Attempt Status</div></div>
          </div>
          <p className="muted">Started: {formatDateTime(attempt.startedAt)}</p>
        </div>
      )}
    </div>
  );
};
