import React, { useEffect, useState } from 'react';
import { Link, useNavigate } from 'react-router-dom';
import { teacherApi } from '../api/client';
import type { Classroom, ResultVisibility } from '../api/types';
import { errorMessage, localInputToUtc } from '../utils/format';

export const ExamCreatePage: React.FC = () => {
  const navigate = useNavigate();
  const [classrooms, setClassrooms] = useState<Classroom[]>([]);
  const [form, setForm] = useState({
    title: '',
    description: '',
    subject: '',
    classroomId: '',
    startsAt: '',
    endsAt: '',
    durationMinutes: '30',
    passingMarks: '0',
    negativeMarkingEnabled: false,
    negativeMarkValue: '0',
    resultVisibility: 'immediate' as ResultVisibility
  });
  const [error, setError] = useState<string | null>(null);
  const [saving, setSaving] = useState(false);

  useEffect(() => {
    teacherApi
      .listClassrooms()
      .then((list: Classroom[]) => setClassrooms(list.filter((c) => c.active)))
      .catch((err: unknown) => setError(errorMessage(err, 'Could not load classrooms')));
  }, []);

  const bind = (key: keyof typeof form) => ({
    id: key,
    value: form[key] as string,
    onChange: (e: React.ChangeEvent<HTMLInputElement | HTMLTextAreaElement | HTMLSelectElement>) => {
      const value = e.target.value;
      setForm((f) => ({ ...f, [key]: value }));
    }
  });

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    setError(null);
    setSaving(true);
    try {
      const created = await teacherApi.createExam({
        title: form.title.trim(),
        description: form.description,
        subject: form.subject,
        classroomId: form.classroomId ? Number(form.classroomId) : null,
        startsAt: localInputToUtc(form.startsAt),
        endsAt: localInputToUtc(form.endsAt),
        durationMinutes: Number(form.durationMinutes),
        passingMarks: Number(form.passingMarks),
        negativeMarkingEnabled: form.negativeMarkingEnabled,
        negativeMarkValue: form.negativeMarkingEnabled ? Number(form.negativeMarkValue) : 0,
        resultVisibility: form.resultVisibility
      });
      navigate(`/teacher/exams/${created.id}`);
    } catch (err) {
      setError(errorMessage(err, 'Could not create the examination'));
      setSaving(false);
    }
  };

  return (
    <div>
      <div className="page-header">
        <div>
          <h1>New examination</h1>
          <p className="subtitle">Saved as a draft. Add questions next, then publish.</p>
        </div>
        <Link to="/teacher/dashboard" className="button">Cancel</Link>
      </div>

      {error && <div className="flash error" role="alert">{error}</div>}

      <form className="card" onSubmit={submit}>
        <div className="field"><label htmlFor="title">Title</label><input {...bind('title')} required minLength={3} maxLength={200} /></div>
        <div className="field"><label htmlFor="description">Description</label><textarea {...bind('description')} maxLength={4000} rows={3} /></div>
        <div className="field"><label htmlFor="subject">Subject</label><input {...bind('subject')} maxLength={120} /></div>
        <div className="field">
          <label htmlFor="classroomId">Classroom</label>
          <select {...bind('classroomId')}>
            <option value="">All students in the institution</option>
            {classrooms.map((c) => <option key={c.id} value={c.id}>{c.name}</option>)}
          </select>
        </div>
        <div className="field"><label htmlFor="startsAt">Opens (your local time)</label><input {...bind('startsAt')} type="datetime-local" required /></div>
        <div className="field"><label htmlFor="endsAt">Closes (your local time)</label><input {...bind('endsAt')} type="datetime-local" required /></div>
        <div className="field"><label htmlFor="durationMinutes">Duration (minutes)</label><input {...bind('durationMinutes')} type="number" min={1} step={1} required /></div>
        <div className="field"><label htmlFor="passingMarks">Passing marks</label><input {...bind('passingMarks')} type="number" min={0} step="0.01" required /></div>
        <div className="field">
          <label className="check">
            <input
              type="checkbox"
              checked={form.negativeMarkingEnabled}
              onChange={(e) => setForm({ ...form, negativeMarkingEnabled: e.target.checked })}
            />
            Negative marking
          </label>
        </div>
        {form.negativeMarkingEnabled && (
          <div className="field"><label htmlFor="negativeMarkValue">Marks deducted per wrong answer</label><input {...bind('negativeMarkValue')} type="number" min={0} step="0.01" required /></div>
        )}
        <div className="field">
          <label htmlFor="resultVisibility">Students see results</label>
          <select {...bind('resultVisibility')}>
            <option value="immediate">Immediately after submitting</option>
            <option value="after_end">After the exam closes</option>
            <option value="manual">Only when I release them</option>
          </select>
        </div>
        <button type="submit" className="button button-primary" disabled={saving}>
          {saving ? 'Creating...' : 'Create draft'}
        </button>
      </form>
    </div>
  );
};
