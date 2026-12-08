import { useEffect, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { api } from './api';
import { CaseDesk, WorkflowDesk } from './workspace';

type Preview = {
  status: 'complete' | 'partial' | 'insufficient_text';
  summary?: string;
  findings: { kind: string; value: string; confidence: string; evidence: { page: number } }[];
  checklist: string[];
  limitations: string[];
};

const headline = { complete: 'Preview ready', partial: 'Partial preview', insufficient_text: 'More readable text is needed' };
const fileLimit = 10 * 1024 * 1024;

export function Dashboard({ email, token, onError }: { email: string; token: string; onError: (error: unknown) => string }) {
  const [view, setView] = useState<'preview' | 'workflow' | 'cases'>('preview');
  const [mode, setMode] = useState<'file' | 'text'>('file');
  const [busy, setBusy] = useState(false);
  const [notice, setNotice] = useState('');
  const [result, setResult] = useState<Preview | null>(null);
  const active = useRef<AbortController | null>(null);
  useEffect(() => () => active.current?.abort(), []);

  async function analyze(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (active.current) return;
    const input = new FormData(event.currentTarget);
    const file = input.get('file');
    const text = input.get('text');
    setResult(null);
    setNotice('');
    if (mode === 'file' && (!(file instanceof File) || !file.size || file.size > fileLimit)) {
      setNotice('Choose a nonempty PDF, PNG, or JPEG file up to 10 MiB.');
      return;
    }
    if (mode === 'text' && (typeof text !== 'string' || !text.trim())) {
      setNotice('Paste some text to analyze.');
      return;
    }

    const controller = new AbortController();
    active.current = controller;
    setBusy(true);
    try {
      const report = await api<Preview>('/document-previews', {
        method: 'POST', body: input, headers: { Authorization: `Bearer ${token}` }, signal: controller.signal,
      }, 75_000);
      setResult(report);
    } catch (error) {
      if (!controller.signal.aborted) setNotice(onError(error));
    } finally {
      if (!controller.signal.aborted) setBusy(false);
      active.current = null;
    }
  }

  return <main id="main" tabIndex={-1} className="wrap dashboard">
    <header className="page-heading"><p className="eyebrow">Workspace</p><h1>Document desk</h1><p className="muted">Signed in as {email}</p></header>
    <nav aria-label="Workspace" className="workspace-nav">
      <button className="secondary" aria-pressed={view === 'preview'} disabled={busy} onClick={() => setView('preview')}>Quick preview</button>
      <button className="secondary" aria-pressed={view === 'workflow'} disabled={busy} onClick={() => setView('workflow')}>Guided analysis</button>
      <button className="secondary" aria-pressed={view === 'cases'} disabled={busy} onClick={() => setView('cases')}>Saved cases</button>
    </nav>
    {view === 'workflow' && <WorkflowDesk token={token} onError={onError} />}
    {view === 'cases' && <CaseDesk token={token} onError={onError} />}
    {view === 'preview' && <><div className="workspace">
      <section className="panel" aria-labelledby="preview-title">
        <p className="eyebrow">PaperPilot</p><h2 id="preview-title">Analyze a document</h2>
        <p className="muted">Preview key terms and next steps. Uploads are processed for this preview and discarded.</p>
        <div className="mode" aria-label="Input method">
          {(['file', 'text'] as const).map(value => <button key={value} className="secondary" aria-pressed={mode === value} disabled={busy}
            onClick={() => { setMode(value); setNotice(''); setResult(null); }}>{value === 'file' ? 'Upload a file' : 'Paste text'}</button>)}
        </div>
        <form className="stack" onSubmit={analyze}>
          {mode === 'file' ? <div><label>Document<input name="file" type="file" accept=".pdf,.png,.jpg,.jpeg,application/pdf,image/png,image/jpeg" required aria-describedby="file-limit" /></label><small id="file-limit" className="muted">PDF, PNG, or JPEG · 10 MiB · 20 PDF pages</small></div>
            : <label>Document text<textarea name="text" rows={7} maxLength={20_000} required /></label>}
          <button className="primary" disabled={busy}>{busy ? 'Reading document…' : 'Analyze document'}</button>
          {busy && <p role="status" className="muted">Scanned documents may take up to a minute.</p>}
          {notice && <p role="alert" className="error">{notice}</p>}
        </form>
      </section>
      <aside className="panel scenarios" aria-labelledby="scenario-title">
        <h2 id="scenario-title">What you can review</h2>
        <dl>
          <div><dt>Job offer</dt><dd>Find the employer, salary, and upfront-payment terms.</dd></div>
          <div><dt>Refund dispute</dt><dd>Find the amount, transaction date, and reason given for rejection.</dd></div>
          <div><dt>Rental agreement</dt><dd>Review rent, deposit, notice, and termination terms.</dd></div>
        </dl>
      </aside>
    </div>
    {result && <section className="panel report" aria-labelledby="results" aria-live="polite">
      <h2 id="results">{headline[result.status]}</h2>
      {result.summary && <p className="lede">{result.summary}</p>}
      {result.findings.length > 0 && <div className="findings">
        <h3>Key findings</h3>
        <ul>{result.findings.map((finding, index) => <li key={`${finding.kind}-${index}`}>
          <span className="finding-label">{finding.kind.replaceAll('_', ' ')}</span><span className="muted">{mode === 'file' ? `Page ${finding.evidence.page} · ` : ''}{finding.confidence} confidence</span>
          <p>{finding.value}</p>
        </li>)}</ul>
      </div>}
      {result.checklist.length > 0 && <div className="checklist"><h3>What to verify</h3><ul>{result.checklist.map(item => <li key={item}>{item}</li>)}</ul></div>}
      {result.limitations.length > 0 && <div className="checklist muted"><h3>Limitations</h3><ul>{result.limitations.map(item => <li key={item}>{item}</li>)}</ul></div>}
    </section>}</>}
  </main>;
}
