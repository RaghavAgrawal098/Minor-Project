import React, { useEffect, useState } from 'react';
import { Link } from 'react-router-dom';
import { teacherApi } from '../api/client';
import type { TeacherExam } from '../api/types';
import { Pager } from '../components/Pager';
import { errorMessage, formatDateTime } from '../utils/format';

export const TeacherDashboardPage: React.FC = () => {
  const [exams, setExams] = useState<TeacherExam[]>([]);
  const [page, setPage] = useState(0);
  const [totalPages, setTotalPages] = useState(0);
  const [loading, setLoading] = useState(true);
  const [error, setError] = useState<string | null>(null);

  useEffect(() => {
    let active = true;
    setLoading(true);
    setError(null);
    teacherApi
      .listExams(page)
      .then((res) => {
        if (!active) return;
        setExams(res.content);
        setTotalPages(res.totalPages);
      })
      .catch((err: unknown) => active && setError(errorMessage(err, 'Failed to load exams')))
      .finally(() => active && setLoading(false));
    return () => { active = false; };
  }, [page]);

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>Teacher Portal</h1>
          <p className="subtitle">Manage assessments, publish them, and inspect scores</p>
        </div>
        <div className="action-row">
          <Link to="/teacher/classrooms" className="button">Classrooms</Link>
          <Link to="/teacher/exams/new" className="button button-primary">New examination</Link>
        </div>
      </div>

      {error && <div className="flash error" role="alert">{error}</div>}

      {loading ? (
        <div className="empty-state">Loading examinations...</div>
      ) : error ? null : exams.length === 0 ? (
        <div className="empty-state"><p>You have not created any examinations yet.</p></div>
      ) : (
        <div className="exam-table-wrap">
          <table className="exam-table">
            <thead>
              <tr><th>Title</th><th>Status</th><th>Questions</th><th>Max Marks</th><th>Duration</th><th>Opens</th><th></th></tr>
            </thead>
            <tbody>
              {exams.map((ex) => (
                <tr key={ex.id}>
                  <td><strong>{ex.title}</strong></td>
                  <td><span className={`pill pill-${ex.status}`}>{ex.status}</span></td>
                  <td>{ex.questionsCount}</td>
                  <td>{ex.maxMarks}</td>
                  <td>{ex.durationMinutes}m</td>
                  <td>{formatDateTime(ex.startsAt)}</td>
                  <td><Link className="button" to={`/teacher/exams/${ex.id}`}>Manage</Link></td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
      <Pager page={page} totalPages={totalPages} onChange={setPage} />
    </div>
  );
};
