import React, { useCallback, useEffect, useState } from 'react';
import { studentApi } from '../api/client';
import type { StudentClassroom } from '../api/types';
import { errorMessage, formatDateTime } from '../utils/format';

export const StudentClassroomsPage: React.FC = () => {
  const [classrooms, setClassrooms] = useState<StudentClassroom[] | null>(null);
  const [joinCode, setJoinCode] = useState('');
  const [busy, setBusy] = useState(false);
  const [msg, setMsg] = useState<{ type: 'error' | 'success'; text: string } | null>(null);

  const load = useCallback(async () => {
    try {
      setClassrooms(await studentApi.listClassrooms());
    } catch (err) {
      setMsg({ type: 'error', text: errorMessage(err, 'Failed to load classrooms') });
    }
  }, []);

  useEffect(() => { load(); }, [load]);

  const handleJoin = async (e: React.FormEvent) => {
    e.preventDefault();
    if (!joinCode.trim()) return;
    setBusy(true);
    try {
      const res = await studentApi.joinClassroom(joinCode.trim().toUpperCase());
      setMsg({ type: 'success', text: `Joined ${res.classroomName}.` });
      setJoinCode('');
      await load();
    } catch (err) {
      setMsg({ type: 'error', text: errorMessage(err, 'Invalid code') });
    } finally {
      setBusy(false);
    }
  };

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>Classrooms</h1>
          <p className="subtitle">Your enrolled classrooms</p>
        </div>
      </div>

      {msg && <div className={`flash ${msg.type}`} role="alert">{msg.text}</div>}

      <form onSubmit={handleJoin} className="card narrow">
        <label htmlFor="joinCode">Join with an invite code</label>
        <div className="form-row">
          <input id="joinCode" maxLength={12} value={joinCode} onChange={(e) => setJoinCode(e.target.value)} placeholder="e.g. ABC2345" required />
          <button type="submit" className="button button-primary" disabled={busy}>Join</button>
        </div>
      </form>

      {classrooms === null ? null : classrooms.length === 0 ? (
        <div className="empty-state">You have not joined any classroom yet.</div>
      ) : (
        <div className="exam-table-wrap">
          <table className="exam-table">
            <thead><tr><th>Name</th><th>Subject</th><th>Teacher</th><th>Joined</th></tr></thead>
            <tbody>
              {classrooms.map((c) => (
                <tr key={c.classroomId}>
                  <td><strong>{c.name}</strong></td>
                  <td>{c.subject || '—'}</td>
                  <td>{c.teacher}</td>
                  <td>{formatDateTime(c.joinedAt)}</td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </div>
  );
};
