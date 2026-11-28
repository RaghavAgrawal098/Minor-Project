import React, { useState } from 'react';
import { Link, useNavigate, useParams } from 'react-router-dom';
import { studentApi } from '../api/client';
import { useAuth } from '../context/AuthContext';
import { errorMessage } from '../utils/format';
import { dashboardPath } from '../utils/navigation';

export const JoinPage: React.FC = () => {
  const { code = '' } = useParams<{ code: string }>();
  const { user, loading } = useAuth();
  const navigate = useNavigate();
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState<string | null>(null);
  const joinCode = code.trim().toUpperCase();
  const next = encodeURIComponent(`/join/${encodeURIComponent(joinCode)}`);

  const join = async () => {
    setBusy(true);
    setError(null);
    try {
      await studentApi.joinClassroom(joinCode);
      navigate('/student/classrooms', { replace: true });
    } catch (err) {
      setError(errorMessage(err, 'Could not join this classroom.'));
      setBusy(false);
    }
  };

  if (loading) return <div className="empty-state">Loading...</div>;

  return (
    <div className="card narrow">
      <h1>Join classroom</h1>
      <p className="subtitle">
        Invite code <code>{joinCode}</code>
      </p>
      {error && <div className="flash error" role="alert">{error}</div>}
      {!user && (
        <div className="action-row">
          <Link className="button button-primary" to={`/login?next=${next}`}>Sign in to join</Link>
          <Link className="button" to={`/register?next=${next}`}>Create a student account</Link>
        </div>
      )}
      {user?.role === 'student' && (
        <button type="button" className="button button-primary" onClick={join} disabled={busy}>
          {busy ? 'Joining...' : 'Join classroom'}
        </button>
      )}
      {user && user.role !== 'student' && (
        <>
          <p className="muted">Only student accounts can join a classroom.</p>
          <div className="action-row">
            <Link className="button" to={dashboardPath(user.role)}>Go to dashboard</Link>
          </div>
        </>
      )}
    </div>
  );
};
