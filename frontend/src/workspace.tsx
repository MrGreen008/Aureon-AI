import { useEffect, useId, useRef, useState } from 'react';
import type { FormEvent } from 'react';
import { ApiError } from './api';
import { activeWorkflow, evidenceAccept, fileError, readable, uploadEvidence, workspaceRequest as request, write } from './workspace-api';
import type { Evidence, Page, Report, SavedCase, Source, Workflow } from './workspace-api';

type Props = { token: string; onError: (failure: unknown) => string };
const titles: Record<string, string> = { offer: 'Job offer review', refund: 'Refund dispute', rent: 'Rental agreement', fraud: 'Suspicious message', general: 'Document review' };
const services: Record<string, string> = { accessai: 'AccessAI', paperpilot: 'PaperPilot', scamshield: 'ScamShield', lifebridge: 'LifeBridge' };
const officialHosts = new Set(['consumerhelpline.gov.in', 'cybercrime.gov.in', 'ncs.gov.in']);

function officialLink(source: Source) {
  try {
    const url = new URL(source.url);
    return url.protocol === 'https:' && officialHosts.has(url.hostname) ? url.href : undefined;
  } catch {
    return undefined;
  }
}

function ReportView({ report }: { report: Report }) {
  const [copied, setCopied] = useState(false);
  const sourcePrefix = useId();
  const draft = report.resolution?.draft;
  return <div className="stack workflow-report">
    <div><h3>Overview</h3><p className="lede" lang={report.language}>{report.summary}</p>
      <p className="muted">{report.summaryMode === 'model' ? 'Model-assisted overview' : 'Reviewed guidance'}</p></div>
    {report.fraud && <section className="result-section">
      <h3>Fraud assessment <span className="status-pill">{readable(report.fraud.risk)} risk</span></h3>
      <p>{report.fraud.explanation}</p>
      <ul>{report.fraud.indicators.map(indicator => <li key={indicator.code}>{indicator.reason}{indicator.reference && <> · Page {indicator.reference.page}</>}</li>)}</ul>
      <ul>{report.fraud.verificationSteps.map(step => <li key={step}>{step}</li>)}</ul>
      {report.fraud.limitations.map(limit => <p key={limit} className="muted">{limit}</p>)}
    </section>}
    {report.documents?.map((document, index) => <section key={document.documentId} className="result-section">
      <h3>Document evidence {report.documents!.length > 1 ? index + 1 : ''}</h3>
      {document.summary && <p>{document.summary}</p>}
      <ul>{document.findings.map((finding, position) => <li key={finding.kind + position}><strong>{readable(finding.kind)}</strong> · Page {finding.evidence.page}<br />{finding.value}</li>)}</ul>
      {document.checklist.length > 0 && <><h4>What to verify</h4><ul>{document.checklist.map(step => <li key={step}>{step}</li>)}</ul></>}
      {document.limitations.map(limit => <p key={limit} className="muted">{limit}</p>)}
    </section>)}
    {report.resolution && <section className="result-section">
      <h3>Official guidance</h3>
      <ol>{report.resolution.steps.map(step => <li key={step.id}><strong>{step.title}</strong><br />{step.instructions} {step.sourceIds.map(source => <a href={'#' + sourcePrefix + '-' + source} key={source}>[{source}]</a>)}</li>)}</ol>
      {report.resolution.sources.map(source => <p key={source.id} id={sourcePrefix + '-' + source.id}>
        <a href={officialLink(source)} target="_blank" rel="noreferrer">{source.title}</a><span className="muted"> · {source.publisher}</span>
      </p>)}
      {draft && <details className="draft"><summary>Review complaint draft</summary>
        <p><strong>{draft.subject}</strong></p><pre>{draft.body}</pre>
        <button className="secondary" onClick={() => {
          void navigator.clipboard?.writeText(draft.subject + '\n\n' + draft.body).then(() => setCopied(true)).catch(() => setCopied(false));
        }}>{copied ? 'Copied' : 'Copy draft'}</button>
      </details>}
    </section>}
    {report.limitations.length > 0 && <ul className="muted workspace-list">{report.limitations.map(limit => <li key={limit}>{limit}</li>)}</ul>}
  </div>;
}

export function WorkflowDesk({ token, onError }: Props) {
  const [busy, setBusy] = useState(false);
  const [message, setMessage] = useState('');
  const [status, setStatus] = useState('');
  const [history, setHistory] = useState<Workflow[]>([]);
  const [workflow, setWorkflow] = useState<Workflow | null>(null);
  const [documents, setDocuments] = useState<Evidence[]>([]);
  const controller = useRef<AbortController | null>(null);
  const caseKey = useRef<{ workflow: string; key: string } | null>(null);
  useEffect(() => {
    const start = new AbortController();
    Promise.all([
      request<Page<Workflow>>(token, '/requests?limit=5', { signal: start.signal }),
      request<Page<Evidence>>(token, '/documents', { signal: start.signal }),
    ]).then(([page, library]) => { setHistory(page.items); setDocuments(library.items); })
      .catch(error => { if (!start.signal.aborted) setMessage(onError(error)); });
    return () => { start.abort(); controller.current?.abort(); };
  }, [token]); // The current authentication session owns this panel.

  function remember(item: Workflow) {
    setWorkflow(item);
    setHistory(values => [item, ...values.filter(value => value.id !== item.id)].slice(0, 5));
  }

  async function follow(id: string, signal: AbortSignal) {
    for (let attempt = 0; attempt < 210 && !signal.aborted; attempt++) {
      const item = await request<Workflow>(token, '/requests/' + id, { signal });
      remember(item);
      if (!activeWorkflow(item)) return;
      await new Promise(resolve => window.setTimeout(resolve, 1000));
    }
    if (!signal.aborted) setStatus('The workflow is still running. Open it from Recent workflows to continue.');
  }

  async function submit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (controller.current) return;
    const form = new FormData(event.currentTarget);
    const files = form.getAll('evidence').filter((part): part is File => part instanceof File && !!part.name);
    const text = String(form.get('context') || '').trim();
    const problem = fileError(files, 3) || (!text && !files.length ? 'Describe the situation or attach evidence.' : '');
    setMessage(problem);
    setStatus('');
    if (problem) return;
    setWorkflow(null);
    setBusy(true);
    const state = new AbortController();
    controller.current = state;
    const uploaded: Evidence[] = [];
    let accepted = false;
    try {
      await uploadEvidence(token, files, state.signal, item => uploaded.push(item));
      const language = String(form.get('language') || '');
      const result = await request<{ id: string }>(token, '/requests', {
        ...write('POST', { ...(text ? { text } : {}), ...(uploaded.length ? { documentIds: uploaded.map(item => item.id) } : {}),
          ...(language ? { preferredLanguage: language } : {}) }, crypto.randomUUID()), signal: state.signal,
      });
      accepted = true;
      setDocuments(items => [...uploaded, ...items]);
      await follow(result.id, state.signal);
    } catch (error) {
      if (!accepted && !state.signal.aborted && error instanceof ApiError) {
        await Promise.allSettled(uploaded.map(item => request(token, '/documents/' + item.id, { method: 'DELETE' })));
        uploaded.length = 0;
      }
      if (!state.signal.aborted) {
        setDocuments(items => [...uploaded.filter(item => !items.some(previous => previous.id === item.id)), ...items]);
        setMessage(onError(error));
      }
    } finally {
      controller.current = null;
      if (!state.signal.aborted) setBusy(false);
    }
  }

  async function openHistory(id: string) {
    if (controller.current) return;
    const state = new AbortController();
    controller.current = state;
    setBusy(true);
    setMessage('');
    setStatus('');
    try {
      await follow(id, state.signal);
    } catch (error) {
      if (!state.signal.aborted) setMessage(onError(error));
    } finally {
      controller.current = null;
      if (!state.signal.aborted) setBusy(false);
    }
  }

  async function saveCase(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!workflow || busy) return;
    const title = String(new FormData(event.currentTarget).get('case-title') || '').trim();
    if (!caseKey.current || caseKey.current.workflow !== workflow.id) {
      caseKey.current = { workflow: workflow.id, key: crypto.randomUUID() };
    }
    setBusy(true);
    setMessage('');
    try {
      const saved = await request<SavedCase>(token, '/cases', write('POST', { title, sourceRequestId: workflow.id }, caseKey.current.key));
      remember({ ...workflow, caseId: saved.id });
      setStatus('Saved to your cases.');
    } catch (error) {
      if (error instanceof ApiError && error.status < 500) caseKey.current = null;
      setMessage(onError(error));
    } finally {
      setBusy(false);
    }
  }

  async function remove(id: string) {
    if (busy || !window.confirm('Delete this upload and analyses that used it?')) return;
    setBusy(true);
    try {
      await request(token, '/documents/' + id, { method: 'DELETE' });
      setDocuments(previous => previous.filter(item => item.id !== id));
      setWorkflow(null);
      const page = await request<Page<Workflow>>(token, '/requests?limit=5');
      setHistory(page.items);
      setStatus('Evidence deleted.');
    } catch (error) { setMessage(onError(error)); }
    finally { setBusy(false); }
  }

  return <>
    <div className="workspace">
      <section className="panel">
        <h2>Guided analysis</h2>
        <form className="stack" onSubmit={submit}>
          <label>Describe what happened<textarea name="context" rows={5} maxLength={20_000} placeholder="For example, a recruiter asked for an upfront fee." /></label>
          <label>Evidence files<input name="evidence" type="file" multiple accept={evidenceAccept} /></label>
          <p className="muted">Up to three PDFs or images, 10 MiB each. Uploaded evidence is saved to your workspace.</p>
          <label>Overview language<select name="language" defaultValue=""><option value="">Detect automatically</option><option value="en">English</option><option value="hi">हिन्दी</option><option value="mr">मराठी</option></select></label>
          <button className="primary" disabled={busy}>Start analysis</button>
        </form>
      </section>
      <aside className="panel">
        <h2>Recent workflows</h2>
        {history.length === 0 && <p className="muted">Your recent analyses appear here.</p>}
        <ul className="history-list">{history.map(item => <li key={item.id}><button className="secondary" disabled={busy}
          onClick={() => { void openHistory(item.id); }}>{titles[item.result?.intent || ''] || 'Analysis'} <span className="muted">· {readable(item.status)}</span><br /><small>{new Date(item.createdAt).toLocaleString()}</small></button></li>)}</ul>
      </aside>
    </div>
    {message && <p className="error workflow-notice" role="alert">{message}</p>}
    {status && <p className="muted workflow-notice" role="status">{status}</p>}
    {busy && <p className="muted workflow-notice" role="status">{workflow ? 'Refreshing workflow…' : 'Preparing your analysis…'}</p>}
    {workflow && <section className="panel report">
      <h2>Analysis result <span className="status-pill">{readable(workflow.status)}</span></h2>
      {workflow.status === 'failed' && <p className="error">No usable evidence was produced. Check the workflow history and try again.</p>}
      {workflow.result && <ReportView report={workflow.result} />}
      {workflow.steps.length > 0 && <details className="draft"><summary>Workflow history</summary>
        <ul className="workspace-list">{workflow.steps.map(step => <li key={step.id}>{services[step.service] || step.service} · {readable(step.operation)} · {readable(step.status)}</li>)}</ul>
      </details>}
      {workflow.result && !workflow.caseId && <form className="stack" onSubmit={saveCase}>
        <label>Case title<input key={workflow.id} name="case-title" required maxLength={160} defaultValue={titles[workflow.result.intent || ''] || 'Analysis case'} /></label>
        <button className="primary" disabled={busy}>Save as case</button>
      </form>}
    </section>}
    {documents.length > 0 && <section className="panel report"><h2>Uploaded evidence</h2>
      <ul className="history-list">{documents.map(item => <li key={item.id} className="case-row">
        <span>{item.fileName}</span><button className="secondary" disabled={busy} onClick={() => { void remove(item.id); }}>Delete evidence</button>
      </li>)}</ul></section>}
  </>;
}

export function CaseDesk({ token, onError }: Props) {
  const [cases, setCases] = useState<SavedCase[]>([]);
  const [cursor, setCursor] = useState<string>();
  const [selected, setSelected] = useState<SavedCase | null>(null);
  const [analyses, setAnalyses] = useState<Workflow[]>([]);
  const [evidence, setEvidence] = useState<Evidence[]>([]);
  const [message, setMessage] = useState('');
  const [busy, setBusy] = useState(false);
  const pending = useRef<AbortController | null>(null);
  useEffect(() => {
    const state = new AbortController();
    request<Page<SavedCase>>(token, '/cases?limit=10', { signal: state.signal })
      .then(page => { setCases(page.items); setCursor(page.nextCursor); })
      .catch(error => { if (!state.signal.aborted) setMessage(onError(error)); });
    return () => { state.abort(); pending.current?.abort(); };
  }, [token]);

  async function operate(action: (signal: AbortSignal) => Promise<void>) {
    if (pending.current) return;
    const state = new AbortController();
    pending.current = state;
    setBusy(true);
    setMessage('');
    try { await action(state.signal); }
    catch (error) { if (!state.signal.aborted) setMessage(onError(error)); }
    finally { pending.current = null; if (!state.signal.aborted) setBusy(false); }
  }

  async function list(signal: AbortSignal, next?: string) {
    const page = await request<Page<SavedCase>>(token, '/cases?limit=10' + (next ? '&cursor=' + encodeURIComponent(next) : ''), { signal });
    setCases(items => next ? [...items, ...page.items.filter(item => !items.some(previous => previous.id === item.id))] : page.items);
    setCursor(page.nextCursor);
  }

  async function show(item: SavedCase, signal: AbortSignal) {
    setSelected(item);
    setCases(items => items.some(previous => previous.id === item.id)
      ? items.map(previous => previous.id === item.id ? item : previous) : [item, ...items]);
    const [files, workflows] = await Promise.all([
      Promise.all(item.documentIds.map(id => request<Evidence>(token, '/documents/' + id, { signal }))),
      request<Page<Workflow>>(token, '/requests?limit=5&caseId=' + item.id, { signal }),
    ]);
    setEvidence(files);
    setAnalyses(workflows.items);
  }

  async function patch(body: unknown, signal: AbortSignal) {
    if (!selected) return;
    try {
      const options = write('PATCH', { revision: selected.revision, ...body as object });
      await show(await request<SavedCase>(token, '/cases/' + selected.id, { ...options, signal }), signal);
    } catch (error) {
      if (error instanceof ApiError && error.status === 409) {
        await show(await request<SavedCase>(token, '/cases/' + selected.id, { signal }), signal);
      }
      throw error;
    }
  }

  function create(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    const form = event.currentTarget;
    const title = String(new FormData(form).get('new-title') || '').trim();
    void operate(async signal => {
      await show(await request<SavedCase>(token, '/cases', { ...write('POST', { title }, crypto.randomUUID()), signal }), signal);
      form.reset();
    });
  }

  function attach(event: FormEvent<HTMLFormElement>) {
    event.preventDefault();
    if (!selected) return;
    const form = event.currentTarget;
    const files = new FormData(form).getAll('case-evidence').filter((value): value is File => value instanceof File && !!value.name);
    const invalid = fileError(files, Math.min(3, 20 - selected.documentIds.length));
    if (invalid || !files.length) { setMessage(invalid || 'Choose at least one file.'); return; }
    void operate(async signal => {
      const uploaded: Evidence[] = [];
      try {
        await uploadEvidence(token, files, signal, item => uploaded.push(item));
        await patch({ documentIds: [...selected.documentIds, ...uploaded.map(item => item.id)] }, signal);
      } catch (error) {
        if (!signal.aborted && error instanceof ApiError) {
          await Promise.allSettled(uploaded.map(item => request(token, '/documents/' + item.id, { method: 'DELETE' })));
        }
        throw error;
      }
      form.reset();
    });
  }

  return <>
    <div className="workspace case-workspace">
      <section className="panel"><h2>Saved cases</h2>
        <form className="stack" onSubmit={create}>
          <label>New case title<input name="new-title" required maxLength={160} /></label>
          <button className="primary" disabled={busy}>Create empty case</button>
        </form>
        <ul className="history-list">{cases.map(item => <li key={item.id}><button className="secondary" aria-pressed={selected?.id === item.id}
          disabled={busy} onClick={() => { void operate(async signal => show(await request<SavedCase>(token, '/cases/' + item.id, { signal }), signal)); }}>
          {item.title} <span className="muted">· {readable(item.status)}</span>
        </button></li>)}</ul>
        {cursor && <button className="text-button" disabled={busy} onClick={() => { void operate(signal => list(signal, cursor)); }}>Load more cases</button>}
      </section>
      {selected && <section className="panel" aria-label="Case details">
        <h2>{selected.title}</h2>
        <label>Case status<select value={selected.status} disabled={busy} onChange={event => {
          const status = event.currentTarget.value;
          void operate(signal => patch({ status }, signal));
        }}><option value="open">Open</option><option value="in_progress">In progress</option><option value="resolved">Resolved</option></select></label>
        <h3 className="case-title">Actions</h3>
        {selected.actions.length ? <ul className="history-list">{selected.actions.map(action => <li key={action.id}>
          <label className="case-check"><input type="checkbox" checked={action.completed} disabled={busy} onChange={event => {
            const completed = event.currentTarget.checked;
            void operate(async signal => {
              setSelected({ ...selected, actions: selected.actions.map(item => item.id === action.id ? { ...item, completed } : item) });
              try {
                await patch({ action: { id: action.id, completed } }, signal);
              } catch (error) {
                if (!signal.aborted && !(error instanceof ApiError && error.status === 409)) {
                  try { await show(await request<SavedCase>(token, '/cases/' + selected.id, { signal }), signal); }
                  catch { setSelected(selected); }
                }
                throw error;
              }
            });
          }} />{action.title}</label>
        </li>)}</ul> : <p className="muted">Analyzed cases can include steps from the latest saved plan.</p>}
        <h3 className="case-title">Evidence</h3>
        <ul className="history-list">{evidence.map(item => <li key={item.id} className="case-row">
          <span>{item.fileName}</span><div className="case-buttons">
            <button className="secondary" disabled={busy} onClick={() => { void operate(signal => patch({ documentIds: selected.documentIds.filter(id => id !== item.id) }, signal)); }}>Unlink</button>
            <button className="secondary" disabled={busy} onClick={() => {
              if (!window.confirm('Delete this upload everywhere it was used?')) return;
              void operate(async signal => {
                await request(token, '/documents/' + item.id, { method: 'DELETE', signal });
                await show(await request<SavedCase>(token, '/cases/' + selected.id, { signal }), signal);
              });
            }}>Delete</button>
          </div>
        </li>)}</ul>
        <form className="stack" onSubmit={attach}><label>Add evidence<input name="case-evidence" type="file" multiple accept={evidenceAccept} required /></label>
          <button className="secondary" disabled={busy}>Attach evidence</button>
        </form>
        {analyses.length > 0 && <div className="case-title"><h3>Saved analyses</h3>
          {analyses.map(analysis => <details className="draft" key={analysis.id}>
            <summary>{titles[analysis.result?.intent || ''] || 'Analysis'} · {readable(analysis.status)}</summary>
            {analysis.result && <ReportView report={analysis.result} />}
          </details>)}
        </div>}
        <button className="text-button case-title" disabled={busy} onClick={() => {
          if (!window.confirm('Delete this case and its saved analyses?')) return;
          void operate(async signal => {
            await request(token, '/cases/' + selected.id, { method: 'DELETE', signal });
            setSelected(null); setEvidence([]); setAnalyses([]); await list(signal);
          });
        }}>Delete case</button>
      </section>}
    </div>
    {message && <p role="alert" className="error workflow-notice">{message}</p>}
  </>;
}
