import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { studentApi } from '../api/client';
import type { StudentExam } from '../api/types';
import { errorMessage, formatDateTime, statusLabel } from '../utils/format';

function examState(ex: StudentExam): { label: string; pill: string } {
  if (ex.attemptStatus) {
    return { label: statusLabel(ex.attemptStatus), pill: ex.attemptStatus === 'in_progress' ? 'active' : 'ended' };
  }
  if (ex.open) return { label: 'open', pill: 'active' };
  if (ex.status === 'closed') return { label: 'closed', pill: 'closed' };
  return new Date(ex.startsAt).getTime() > Date.now()
    ? { label: 'upcoming', pill: 'upcoming' }
    : { label: 'ended', pill: 'ended' };
}

export const StudentDashboardPage: React.FC = () => {
  const [exams, setExams] = useState<StudentExam[]>([]);
  const [loading, setLoading] = useState(true);
  const [errorMsg, setErrorMsg] = useState<string | null>(null);

  useEffect(() => {
    studentApi
      .listExams()
      .then((res) => setExams(res))
      .catch((err: unknown) => setErrorMsg(errorMessage(err, 'Could not load examinations')))
      .finally(() => setLoading(false));
  }, []);

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>Student Dashboard</h1>
          <p className="subtitle">View scheduled assessments and check your scores</p>
        </div>
        <Link to="/student/classrooms" className="button">Join Classroom</Link>
      </div>

      {errorMsg && <div className="flash error" role="alert">{errorMsg}</div>}

      {loading ? (
        <div className="empty-state">Loading your examinations...</div>
      ) : errorMsg ? null : exams.length === 0 ? (
        <div className="empty-state">
          <p>No exams currently available for your classrooms.</p>
          <p>Join a classroom using an invite code to view assigned tests.</p>
        </div>
      ) : (
        <div className="exam-table-wrap">
          <table className="exam-table">
            <thead>
              <tr>
                <th>Title</th>
                <th>Opens</th>
                <th>Closes</th>
                <th>Duration</th>
                <th>Max Marks</th>
                <th>Status</th>
                <th>Action</th>
              </tr>
            </thead>
            <tbody>
              {exams.map((ex) => {
                const state = examState(ex);
                const finished = ex.attemptStatus === 'submitted' || ex.attemptStatus === 'expired';
                return (
                  <tr key={ex.id}>
                    <td><strong>{ex.title}</strong></td>
                    <td>{formatDateTime(ex.startsAt)}</td>
                    <td>{formatDateTime(ex.endsAt)}</td>
                    <td>{ex.durationMinutes} mins</td>
                    <td>{ex.maxMarks}</td>
                    <td><span className={`pill pill-${state.pill}`}>{state.label}</span></td>
                    <td>
                      {finished ? (
                        <Link className="button" to={`/student/exams/${ex.id}/result`}>View result</Link>
                      ) : (
                        <Link className="button button-primary" to={`/student/exams/${ex.id}`}>
                          {ex.attemptStatus === 'in_progress' ? 'Resume' : 'View'}
                        </Link>
                      )}
                    </td>
                  </tr>
                );
              })}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
};
