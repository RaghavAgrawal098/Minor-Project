import React, { useCallback, useEffect, useState } from 'react';
import { teacherApi } from '../api/client';
import type { Classroom } from '../api/types';
import { ClassroomPanel } from '../components/ClassroomPanel';
import { errorMessage } from '../utils/format';

export const TeacherClassroomsPage: React.FC = () => {
  const [classrooms, setClassrooms] = useState<Classroom[] | null>(null);
  const [selected, setSelected] = useState<number | null>(null);
  const [name, setName] = useState('');
  const [subject, setSubject] = useState('');
  const [busy, setBusy] = useState(false);
  const [msg, setMsg] = useState<{ type: 'error' | 'success'; text: string } | null>(null);

  const load = useCallback(async () => {
    try {
      setClassrooms(await teacherApi.listClassrooms());
    } catch (err) {
      setMsg({ type: 'error', text: errorMessage(err, 'Failed to load classrooms') });
    }
  }, []);

  useEffect(() => { load(); }, [load]);

  const create = async (e: React.FormEvent) => {
    e.preventDefault();
    setBusy(true);
    setMsg(null);
    try {
      const created = await teacherApi.createClassroom(name.trim(), subject.trim());
      setMsg({ type: 'success', text: `Classroom "${created.name}" created.` });
      setName('');
      setSubject('');
      setSelected(created.id);
      await load();
    } catch (err) {
      setMsg({ type: 'error', text: errorMessage(err, 'Create failed') });
    } finally {
      setBusy(false);
    }
  };

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>Classrooms</h1>
          <p className="subtitle">Manage your teaching cohorts</p>
        </div>
      </div>

      {msg && <div className={`flash ${msg.type}`} role="alert">{msg.text}</div>}

      <form onSubmit={create} className="card narrow">
        <label htmlFor="className">Create classroom</label>
        <div className="form-row">
          <input id="className" value={name} onChange={(e) => setName(e.target.value)} placeholder="Classroom name" required minLength={2} maxLength={120} />
          <input aria-label="Subject" value={subject} onChange={(e) => setSubject(e.target.value)} placeholder="Subject" maxLength={120} />
          <button type="submit" className="button button-primary" disabled={busy}>Create</button>
        </div>
      </form>

      {classrooms === null ? null : classrooms.length === 0 ? (
        <div className="empty-state">No classrooms yet.</div>
      ) : (
        <div className="exam-table-wrap">
          <table className="exam-table">
            <thead><tr><th>Name</th><th>Subject</th><th>Join code</th><th>Students</th><th>Status</th><th></th></tr></thead>
            <tbody>
              {classrooms.map((c) => (
                <tr key={c.id}>
                  <td><strong>{c.name}</strong></td>
                  <td>{c.subject || '—'}</td>
                  <td><code>{c.joinCode}</code></td>
                  <td>{c.studentCount}</td>
                  <td><span className={`pill ${c.active ? 'pill-active' : 'pill-closed'}`}>{c.active ? 'Active' : 'Archived'}</span></td>
                  <td>
                    <button type="button" className="button" aria-pressed={selected === c.id} onClick={() => setSelected(c.id)}>Manage</button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}

      {selected !== null && <ClassroomPanel key={selected} id={selected} onChanged={load} />}
    </div>
  );
};
