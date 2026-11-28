import React, { useCallback, useEffect, useRef, useState } from 'react';
import { teacherApi } from '../api/client';
import type { ClassroomDetail } from '../api/types';
import { errorMessage, formatDateTime } from '../utils/format';

interface ImportResult {
  addedCount: number;
  alreadyMembers: string[];
  unmatchedEmails: string[];
}

export const ClassroomPanel: React.FC<{ id: number; onChanged: () => void }> = ({ id, onChanged }) => {
  const [room, setRoom] = useState<ClassroomDetail | null>(null);
  const [email, setEmail] = useState('');
  const [file, setFile] = useState<File | null>(null);
  const [imported, setImported] = useState<ImportResult | null>(null);
  const [busy, setBusy] = useState(false);
  const [msg, setMsg] = useState<{ type: 'error' | 'success'; text: string } | null>(null);
  const fileRef = useRef<HTMLInputElement>(null);

  const load = useCallback(async () => {
    setRoom(await teacherApi.getClassroom(id));
  }, [id]);

  useEffect(() => {
    load().catch((err) => setMsg({ type: 'error', text: errorMessage(err, 'Could not load the classroom') }));
  }, [load]);

  const run = async (action: () => Promise<unknown>, success: string) => {
    setBusy(true);
    setMsg(null);
    try {
      await action();
      setMsg({ type: 'success', text: success });
      await load();
      onChanged();
    } catch (err) {
      setMsg({ type: 'error', text: errorMessage(err, 'The action failed') });
    } finally {
      setBusy(false);
    }
  };

  const addStudent = (e: React.FormEvent) => {
    e.preventDefault();
    run(async () => {
      await teacherApi.addStudent(id, email.trim());
      setEmail('');
    }, 'Student added.');
  };

  const upload = (e: React.FormEvent) => {
    e.preventDefault();
    if (!file) return;
    setImported(null);
    run(async () => {
      const data = new FormData();
      data.append('file', file);
      setImported(await teacherApi.importCsv(id, data));
      setFile(null);
      if (fileRef.current) fileRef.current.value = '';
    }, 'CSV processed.');
  };

  const copyLink = async (link: string) => {
    try {
      await navigator.clipboard.writeText(link);
      setMsg({ type: 'success', text: 'Invite link copied.' });
    } catch {
      setMsg({ type: 'error', text: 'Could not copy. Select the link and copy it manually.' });
    }
  };

  if (!room) {
    return msg
      ? <div className="flash error section-spacer" role="alert">{msg.text}</div>
      : <div className="empty-state section-spacer">Loading classroom...</div>;
  }

  const inviteLink = `${window.location.origin}/join/${room.joinCode}`;

  return (
    <section className="card section-spacer" aria-label={`Manage ${room.name}`}>
      <h2>{room.name}</h2>
      {msg && <div className={`flash ${msg.type}`} role="alert">{msg.text}</div>}
      <p>Join code: <code>{room.joinCode}</code></p>
      <p>Invite link: <code className="break">{inviteLink}</code></p>
      {!room.active && <p className="muted">Archived classrooms do not accept the join code.</p>}
      <div className="action-row">
        <button type="button" className="button" onClick={() => copyLink(inviteLink)}>Copy invite link</button>
        <button type="button" className="button" disabled={busy}
          onClick={() => window.confirm('Create a new code? The old code and link will stop working.')
            && run(() => teacherApi.regenerateCode(id), 'New join code created.')}>
          Regenerate code
        </button>
        {room.active ? (
          <button type="button" className="button button-danger" disabled={busy}
            onClick={() => window.confirm('Archive this classroom?') && run(() => teacherApi.archiveClassroom(id), 'Classroom archived.')}>
            Archive
          </button>
        ) : (
          <button type="button" className="button" disabled={busy}
            onClick={() => run(() => teacherApi.reactivateClassroom(id), 'Classroom reactivated.')}>
            Reactivate
          </button>
        )}
      </div>

      <form onSubmit={addStudent} className="field">
        <label htmlFor="studentEmail">Add a student by email</label>
        <div className="form-row">
          <input id="studentEmail" type="email" required value={email} onChange={(e) => setEmail(e.target.value)} placeholder="student@institution.edu" />
          <button type="submit" className="button button-primary" disabled={busy}>Add</button>
        </div>
      </form>

      <form onSubmit={upload} className="field">
        <label htmlFor="csv">Bulk add from CSV (one email per row, first column)</label>
        <div className="form-row">
          <input id="csv" ref={fileRef} type="file" accept=".csv,text/csv" required onChange={(e) => setFile(e.target.files?.[0] || null)} />
          <button type="submit" className="button button-primary" disabled={busy || !file}>Upload</button>
        </div>
      </form>

      {imported && (
        <div className="flash info" role="status">
          <p>Added: {imported.addedCount}</p>
          {imported.alreadyMembers.length > 0 && <p className="break">Already members: {imported.alreadyMembers.join(', ')}</p>}
          {imported.unmatchedEmails.length > 0 && <p className="break">No student account: {imported.unmatchedEmails.join(', ')}</p>}
        </div>
      )}

      <h3>Members ({room.members.length})</h3>
      {room.members.length === 0 ? (
        <div className="empty-state">No students yet.</div>
      ) : (
        <div className="exam-table-wrap">
          <table className="exam-table">
            <thead><tr><th>Name</th><th>Email</th><th>Added by</th><th>Joined</th><th></th></tr></thead>
            <tbody>
              {room.members.map((m) => (
                <tr key={m.studentId}>
                  <td>{m.name}</td>
                  <td>{m.email}</td>
                  <td>{m.addedBy === 'join_code' ? 'Join code' : 'Teacher'}</td>
                  <td>{formatDateTime(m.joinedAt)}</td>
                  <td>
                    <button type="button" className="button button-danger" disabled={busy}
                      onClick={() => window.confirm(`Remove ${m.name} from this classroom?`)
                        && run(() => teacherApi.removeStudent(id, m.studentId), 'Student removed.')}>
                      Remove
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  );
};
