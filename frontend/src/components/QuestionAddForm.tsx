import React, { useRef, useState } from 'react';

export interface NewQuestion {
  text: string;
  marks: number;
  options: { text: string; correct: boolean }[];
}

export const QuestionAddForm: React.FC<{ busy: boolean; onAdd: (q: NewQuestion) => Promise<boolean> }> = ({ busy, onAdd }) => {
  const nextKey = useRef(2);
  const blank = () => [{ key: 0, text: '' }, { key: 1, text: '' }];
  const [text, setText] = useState('');
  const [marks, setMarks] = useState('1');
  const [options, setOptions] = useState(blank);
  const [correct, setCorrect] = useState(0);

  const submit = async (e: React.FormEvent) => {
    e.preventDefault();
    const ok = await onAdd({
      text: text.trim(),
      marks: Number(marks),
      options: options.map((o) => ({ text: o.text.trim(), correct: o.key === correct }))
    });
    if (ok) {
      setText('');
      setMarks('1');
      setOptions(blank());
      setCorrect(0);
    }
  };

  const remove = (key: number) => {
    const rest = options.filter((o) => o.key !== key);
    setOptions(rest);
    if (correct === key) setCorrect(rest[0].key);
  };

  return (
    <form className="card section-spacer" onSubmit={submit}>
      <h2>Add question</h2>
      <div className="field">
        <label htmlFor="qText">Question</label>
        <textarea id="qText" rows={3} required maxLength={4000} value={text} onChange={(e) => setText(e.target.value)} />
      </div>
      <div className="field">
        <label htmlFor="qMarks">Marks</label>
        <input id="qMarks" type="number" min="0.01" step="0.01" max="9999.99" required value={marks} onChange={(e) => setMarks(e.target.value)} />
      </div>
      <fieldset className="field">
        <legend>Options (select the correct one)</legend>
        {options.map((o, i) => (
          <div className="option-row" key={o.key}>
            <input type="radio" name="correct" aria-label={`Option ${i + 1} is correct`} checked={correct === o.key} onChange={() => setCorrect(o.key)} />
            <input
              type="text"
              aria-label={`Option ${i + 1}`}
              placeholder={`Option ${i + 1}`}
              required
              maxLength={500}
              value={o.text}
              onChange={(e) => {
                const value = e.target.value;
                setOptions(options.map((x) => (x.key === o.key ? { ...x, text: value } : x)));
              }}
            />
            <button type="button" className="button" disabled={options.length <= 2} onClick={() => remove(o.key)}>Remove</button>
          </div>
        ))}
        <button type="button" className="button" disabled={options.length >= 6}
          onClick={() => setOptions([...options, { key: nextKey.current++, text: '' }])}>
          Add option
        </button>
      </fieldset>
      <button type="submit" className="button button-primary" disabled={busy}>Add question</button>
    </form>
  );
};
